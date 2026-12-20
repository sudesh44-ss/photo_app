package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.DoodleBrushStyle
import com.example.photo.engine.editor.DoodleMarkEngine
import com.example.photo.engine.editor.DoodleMarkSubTab
import com.example.photo.engine.editor.DoodleStroke
import com.example.photo.engine.editor.MarkShapeAnnotation
import com.example.photo.engine.editor.MarkShapeType
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val DOODLE_MARK_SWATCHES = listOf(
    0xFFFFFFFF.toInt(),
    0xFF0A0A0D.toInt(),
    0xFF38BDF8.toInt(),
    0xFF3B82F6.toInt(),
    0xFF22C55E.toInt(),
    0xFFFACC15.toInt(),
    0xFFF97316.toInt(),
    0xFFEF4444.toInt(),
    0xFFFB7185.toInt(),
    0xFFA855F7.toInt(),
    0xFF14B8A6.toInt(),
    0xFFE2E8F0.toInt()
)

private enum class MarkInteractionMode {
    NONE,
    DRAG_MOVE,
    DRAG_ROTATE_RESIZE,
    TWO_FINGER_TRANSFORM
}

/**
 * Pure screen-to-image transform inverse for `1x..5x` Doodle pinch-zoom & pan around center pivot.
 */
internal fun containerToNormalizedImagePoint(
    screenX: Float,
    screenY: Float,
    boxW: Float,
    boxH: Float,
    zoomScale: Float,
    panOffset: Offset
): NormalizedPoint {
    val safeZoom = zoomScale.coerceAtLeast(1f)
    val safeW = boxW.coerceAtLeast(1f)
    val safeH = boxH.coerceAtLeast(1f)
    val imgX = (screenX - safeW * 0.5f - panOffset.x) / safeZoom + safeW * 0.5f
    val imgY = (screenY - safeH * 0.5f - panOffset.y) / safeZoom + safeH * 0.5f
    return NormalizedPoint(
        x = (imgX / safeW).coerceIn(0f, 1f),
        y = (imgY / safeH).coerceIn(0f, 1f)
    )
}

internal fun clampDoodlePan(pan: Offset, zoomScale: Float, boxW: Float, boxH: Float): Offset {
    if (zoomScale <= 1.01f) return Offset.Zero
    val maxX = ((zoomScale - 1f) * boxW * 0.5f).coerceAtLeast(0f)
    val maxY = ((zoomScale - 1f) * boxH * 0.5f).coerceAtLeast(0f)
    return Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
}

/**
 * Shared 1-finger stroke + 2-finger pinch-to-zoom (`1.0x..5.0x`) & pan gesture router
 * used by Doodle, Mosaic, and Markup overlays so coordinates stay synced in zoomed space.
 */
internal suspend fun androidx.compose.ui.input.pointer.PointerInputScope.awaitBrushDrawOrZoomPan(
    boxW: Float,
    boxH: Float,
    getZoom: () -> Float,
    getPan: () -> Offset,
    onZoomPanChange: (Float, Offset) -> Unit,
    onStartPoint: (NormalizedPoint) -> Unit,
    onMovePoint: (NormalizedPoint) -> Unit,
    onCommitStroke: (cancelledForPinch: Boolean) -> Unit,
    onCancelStroke: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downTime = System.currentTimeMillis()
        var isMultiTouchZoom = false
        var pointCount = 1
        onStartPoint(containerToNormalizedImagePoint(down.position.x, down.position.y, boxW, boxH, getZoom(), getPan()))

        while (true) {
            val ev = awaitPointerEvent()
            val pressedCount = ev.changes.count { it.pressed }
            if (pressedCount == 0) break

            if (pressedCount >= 2) {
                if (!isMultiTouchZoom) {
                    val cancelledForPinch = System.currentTimeMillis() - downTime < 160L || pointCount <= 4
                    onCommitStroke(cancelledForPinch)
                    isMultiTouchZoom = true
                }
                val zoomDelta = ev.calculateZoom()
                val panDelta = ev.calculatePan()
                val nextZoom = (getZoom() * zoomDelta).coerceIn(1f, 5f)
                val nextPan = clampDoodlePan(getPan() + panDelta, nextZoom, boxW, boxH)
                onZoomPanChange(nextZoom, nextPan)
                ev.changes.forEach { it.consume() }
            } else if (!isMultiTouchZoom) {
                val c = ev.changes.firstOrNull { it.pressed } ?: continue
                if (c.position != c.previousPosition) {
                    c.consume()
                    pointCount++
                    onMovePoint(containerToNormalizedImagePoint(c.position.x, c.position.y, boxW, boxH, getZoom(), getPan()))
                }
            }
        }

        if (isMultiTouchZoom) {
            onCancelStroke()
        } else {
            onCommitStroke(false)
        }
    }
}

@Composable
fun DoodleMarkCanvasOverlay(
    subTab: DoodleMarkSubTab,
    activeBrush: DoodleBrushStyle,
    activeColorArgb: Int,
    brushWidthNorm: Float,
    isEraserMode: Boolean,
    customTextPhrase: String,
    isEyedropperActive: Boolean,
    sourceBitmap: Bitmap?,
    doodleStrokes: List<DoodleStroke>,
    markShapes: List<MarkShapeAnnotation>,
    selectedMarkId: Long?,
    zoomScale: Float,
    panOffset: Offset,
    onZoomPanChange: (Float, Offset) -> Unit,
    onEyedropperSampled: (Int, Boolean) -> Unit,
    onDoodleStrokeCompleted: (DoodleStroke) -> Unit,
    onSelectMark: (Long?) -> Unit,
    onUpdateMark: (MarkShapeAnnotation) -> Unit,
    onDeleteMark: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var livePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var liveEraserPos by remember { mutableStateOf<NormalizedPoint?>(null) }
    var loupeOffset by remember { mutableStateOf<Offset?>(null) }
    var loupeColor by remember { mutableIntStateOf(0xFFFFFFFF.toInt()) }

    val latestSubTab by rememberUpdatedState(subTab)
    val latestBrush by rememberUpdatedState(activeBrush)
    val latestColor by rememberUpdatedState(activeColorArgb)
    val latestWidth by rememberUpdatedState(brushWidthNorm)
    val latestEraser by rememberUpdatedState(isEraserMode)
    val latestCustomText by rememberUpdatedState(customTextPhrase)
    val latestEyedropper by rememberUpdatedState(isEyedropperActive)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestShapes by rememberUpdatedState(markShapes)
    val latestSelectedId by rememberUpdatedState(selectedMarkId)
    val latestOnZoomPan by rememberUpdatedState(onZoomPanChange)
    val latestOnComplete by rememberUpdatedState(onDoodleStrokeCompleted)
    val latestOnSelectMark by rememberUpdatedState(onSelectMark)
    val latestOnUpdateMark by rememberUpdatedState(onUpdateMark)
    val latestOnDeleteMark by rememberUpdatedState(onDeleteMark)
    val latestOnEyedropper by rememberUpdatedState(onEyedropperSampled)

    val handleHitRadiusPx = with(density) { 44.dp.toPx() }
    val minMarkDimPx = with(density) { 48.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // 1. Synchronous Offscreen Layer rendering ALL committed doodles + active live stroke + Mark shapes
        //    so there is ZERO 1-frame flicker when lifting finger or rotating shapes (`103417` & `103418`).
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
            val activeStroke = livePoints
                .takeIf { it.isNotEmpty() && !isEraserMode && !isEyedropperActive }
                ?.let { pts ->
                    DoodleStroke(
                        id = 999L,
                        style = activeBrush,
                        colorArgb = activeColorArgb,
                        strokeWidthNorm = brushWidthNorm,
                        isEraser = false,
                        customText = customTextPhrase,
                        points = pts
                    )
                }
            val visibleDoodles = if (activeStroke != null) doodleStrokes + activeStroke else doodleStrokes
            if (visibleDoodles.isNotEmpty()) {
                drawIntoCanvas { c ->
                    val native = c.nativeCanvas
                    val saved = native.saveLayer(0f, 0f, size.width, size.height, null)
                    try {
                        DoodleMarkEngine.drawDoodleStrokesOnCanvas(
                            canvas = native,
                            width = size.width,
                            height = size.height,
                            strokes = visibleDoodles
                        )
                    } finally {
                        native.restoreToCount(saved)
                    }
                }
            }

            if (markShapes.isNotEmpty()) {
                drawIntoCanvas { c ->
                    DoodleMarkEngine.drawMarkShapesOnCanvas(
                        canvas = c.nativeCanvas,
                        width = size.width,
                        height = size.height,
                        shapes = markShapes
                    )
                }
            }

            // Selected Mark shape selection chrome + handles rendered cleanly at transformed coordinates
            if (!isEyedropperActive && subTab == DoodleMarkSubTab.MARK && markShapes.isNotEmpty()) {
                val activeMarkId = selectedMarkId ?: markShapes.last().id
                val selShape = markShapes.firstOrNull { it.id == activeMarkId }
                if (selShape != null) {
                    val cx = selShape.centerXNorm * size.width
                    val cy = selShape.centerYNorm * size.height
                    val wPx = max(selShape.widthNorm * size.width, minMarkDimPx)
                    val hPx = max(selShape.heightNorm * size.height, minMarkDimPx)
                    val pad = 8.dp.toPx()
                    val halfW = wPx * 0.5f + pad
                    val halfH = hPx * 0.5f + pad

                    rotate(degrees = selShape.rotationDeg, pivot = Offset(cx, cy)) {
                        drawRoundRect(
                            color = Color(0xFF38BDF8),
                            topLeft = Offset(cx - halfW, cy - halfH),
                            size = androidx.compose.ui.geometry.Size(halfW * 2f, halfH * 2f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx())
                        )

                        // Top-Left red delete badge (`✕`)
                        val delCenter = Offset(cx - halfW, cy - halfH)
                        val rBadge = 12.dp.toPx()
                        drawCircle(Color(0xFFEF4444), radius = rBadge, center = delCenter)
                        drawCircle(Color.White, radius = rBadge, center = delCenter, style = Stroke(width = 1.5.dp.toPx()))
                        val xr = 4.5.dp.toPx()
                        drawLine(Color.White, Offset(delCenter.x - xr, delCenter.y - xr), Offset(delCenter.x + xr, delCenter.y + xr), strokeWidth = 2.dp.toPx())
                        drawLine(Color.White, Offset(delCenter.x + xr, delCenter.y - xr), Offset(delCenter.x - xr, delCenter.y + xr), strokeWidth = 2.dp.toPx())

                        // Bottom-Right blue rotate & resize badge (`↻`)
                        val rotCenter = Offset(cx + halfW, cy + halfH)
                        val rRot = 13.dp.toPx()
                        drawCircle(Color(0xFF0EA5E9), radius = rRot, center = rotCenter)
                        drawCircle(Color.White, radius = rRot, center = rotCenter, style = Stroke(width = 1.5.dp.toPx()))
                        drawArc(
                            color = Color.White,
                            startAngle = -55f,
                            sweepAngle = 250f,
                            useCenter = false,
                            topLeft = Offset(rotCenter.x - 5.5.dp.toPx(), rotCenter.y - 5.5.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(11.dp.toPx(), 11.dp.toPx()),
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }
            }

            if (livePoints.isNotEmpty() && isEraserMode && !isEyedropperActive) {
                val pt = liveEraserPos ?: livePoints.last()
                val rPx = (brushWidthNorm * min(size.width, size.height) * 0.7f).coerceAtLeast(10f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.25f),
                    radius = rPx,
                    center = Offset(pt.x * size.width, pt.y * size.height)
                )
                drawCircle(
                    color = Color.White,
                    radius = rPx,
                    center = Offset(pt.x * size.width, pt.y * size.height),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // 2. Unified Multi-Touch Router (`awaitEachGesture`):
        //    - Eyedropper sample
        //    - Doodle: 1-finger draw in normalized zoom-inverse space vs. 2-finger pinch-to-zoom (1x..5x) + pan
        //    - Mark: Priority 44dp hit-test on Delete (✕) & Rotate/Resize (↻) handles before body move + 2-finger twist/pinch
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxW, boxH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        val w = boxW
                        val h = boxH

                        if (latestEyedropper) {
                            val pt0 = containerToNormalizedImagePoint(down.position.x, down.position.y, w, h, latestZoom, latestPan)
                            loupeOffset = down.position
                            loupeColor = sampleBitmapPixel(sourceBitmap, pt0.x, pt0.y)
                            latestOnEyedropper(loupeColor, false)
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                                val c = ev.changes.firstOrNull { it.pressed } ?: continue
                                c.consume()
                                val pt = containerToNormalizedImagePoint(c.position.x, c.position.y, w, h, latestZoom, latestPan)
                                loupeOffset = c.position
                                loupeColor = sampleBitmapPixel(sourceBitmap, pt.x, pt.y)
                                latestOnEyedropper(loupeColor, false)
                            }
                            latestOnEyedropper(loupeColor, true)
                            loupeOffset = null
                            return@awaitEachGesture
                        }

                        if (latestSubTab == DoodleMarkSubTab.DOODLE) {
                            var isMultiTouchZoom = false
                            val pt0 = containerToNormalizedImagePoint(down.position.x, down.position.y, w, h, latestZoom, latestPan)
                            if (latestEraser) liveEraserPos = pt0
                            livePoints = listOf(pt0)

                            while (true) {
                                val ev = awaitPointerEvent()
                                val pressedCount = ev.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2) {
                                    // Cancel short accidental first-finger dot when user starts 2-finger pinch-zoom
                                    if (!isMultiTouchZoom && (System.currentTimeMillis() - downTime < 160L || livePoints.size <= 4)) {
                                        livePoints = emptyList()
                                        liveEraserPos = null
                                    } else if (!isMultiTouchZoom && livePoints.isNotEmpty()) {
                                        val commitStroke = DoodleStroke(
                                            id = System.nanoTime(),
                                            style = latestBrush,
                                            colorArgb = latestColor,
                                            strokeWidthNorm = latestWidth,
                                            isEraser = latestEraser,
                                            customText = latestCustomText,
                                            points = livePoints
                                        )
                                        Snapshot.withMutableSnapshot {
                                            latestOnComplete(commitStroke)
                                            livePoints = emptyList()
                                            liveEraserPos = null
                                        }
                                    }
                                    isMultiTouchZoom = true
                                    val zoomDelta = ev.calculateZoom()
                                    val panDelta = ev.calculatePan()
                                    val nextZoom = (latestZoom * zoomDelta).coerceIn(1f, 5f)
                                    val nextPan = clampDoodlePan(latestPan + panDelta, nextZoom, w, h)
                                    latestOnZoomPan(nextZoom, nextPan)
                                    ev.changes.forEach { it.consume() }
                                } else if (!isMultiTouchZoom) {
                                    val c = ev.changes.firstOrNull { it.pressed } ?: continue
                                    if (c.position != c.previousPosition) {
                                        c.consume()
                                        val pt = containerToNormalizedImagePoint(c.position.x, c.position.y, w, h, latestZoom, latestPan)
                                        if (latestEraser) liveEraserPos = pt
                                        livePoints = livePoints + pt
                                    }
                                }
                            }

                            if (!isMultiTouchZoom && livePoints.isNotEmpty()) {
                                val finished = DoodleStroke(
                                    id = System.nanoTime(),
                                    style = latestBrush,
                                    colorArgb = latestColor,
                                    strokeWidthNorm = latestWidth,
                                    isEraser = latestEraser,
                                    customText = latestCustomText,
                                    points = livePoints
                                )
                                Snapshot.withMutableSnapshot {
                                    latestOnComplete(finished)
                                    livePoints = emptyList()
                                    liveEraserPos = null
                                }
                            } else {
                                livePoints = emptyList()
                                liveEraserPos = null
                            }
                            return@awaitEachGesture
                        }

                        // SubTab == MARK: world-space hit testing for Delete & Rotate/Resize handles
                        val pt0 = containerToNormalizedImagePoint(down.position.x, down.position.y, w, h, latestZoom, latestPan)
                        val touchImgX = pt0.x * w
                        val touchImgY = pt0.y * h
                        val shapes = latestShapes
                        val currentSelId = latestSelectedId ?: shapes.lastOrNull()?.id
                        val selShape = shapes.firstOrNull { it.id == currentSelId }

                        var mode = MarkInteractionMode.NONE
                        var activeShapeId: Long? = null

                        if (selShape != null) {
                            val scx = selShape.centerXNorm * w
                            val scy = selShape.centerYNorm * h
                            val wPx = max(selShape.widthNorm * w, minMarkDimPx)
                            val hPx = max(selShape.heightNorm * h, minMarkDimPx)
                            val pad = with(density) { 8.dp.toPx() }
                            val halfW = wPx * 0.5f + pad
                            val halfH = hPx * 0.5f + pad
                            val rad = selShape.rotationDeg * (PI / 180.0)
                            val cosA = cos(rad).toFloat()
                            val sinA = sin(rad).toFloat()

                            fun toWorld(localDx: Float, localDy: Float): Offset = Offset(
                                x = scx + localDx * cosA - localDy * sinA,
                                y = scy + localDx * sinA + localDy * cosA
                            )

                            val delWorld = toWorld(-halfW, -halfH)
                            val rotWorld = toWorld(halfW, halfH)
                            val distDel = hypot(touchImgX - delWorld.x, touchImgY - delWorld.y)
                            val distRot = hypot(touchImgX - rotWorld.x, touchImgY - rotWorld.y)

                            if (distRot <= handleHitRadiusPx) {
                                mode = MarkInteractionMode.DRAG_ROTATE_RESIZE
                                activeShapeId = selShape.id
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (distDel <= handleHitRadiusPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnDeleteMark(selShape.id)
                                return@awaitEachGesture
                            }
                        }

                        if (mode == MarkInteractionMode.NONE) {
                            // Hit test any shape body (topmost first)
                            val hit = shapes.asReversed().firstOrNull { s ->
                                val scx = s.centerXNorm * w
                                val scy = s.centerYNorm * h
                                val wPx = max(s.widthNorm * w, minMarkDimPx)
                                val hPx = max(s.heightNorm * h, minMarkDimPx)
                                val rad = -s.rotationDeg * (PI / 180.0)
                                val dx = touchImgX - scx
                                val dy = touchImgY - scy
                                val lx = dx * cos(rad).toFloat() - dy * sin(rad).toFloat()
                                val ly = dx * sin(rad).toFloat() + dy * cos(rad).toFloat()
                                kotlin.math.abs(lx) <= wPx * 0.55f + 16f && kotlin.math.abs(ly) <= hPx * 0.55f + 16f
                            }
                            if (hit != null) {
                                activeShapeId = hit.id
                                latestOnSelectMark(hit.id)
                                mode = MarkInteractionMode.DRAG_MOVE
                            } else {
                                latestOnSelectMark(null)
                            }
                        }

                        var prevTouchImg = Offset(touchImgX, touchImgY)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressedCount = ev.changes.count { it.pressed }
                            if (pressedCount == 0) break

                            if (pressedCount >= 2 && activeShapeId != null) {
                                mode = MarkInteractionMode.TWO_FINGER_TRANSFORM
                                val target = latestShapes.firstOrNull { it.id == activeShapeId } ?: continue
                                val z = ev.calculateZoom()
                                val r = ev.calculateRotation()
                                val p = ev.calculatePan()
                                val updated = target.copy(
                                    centerXNorm = (target.centerXNorm + p.x / (w * latestZoom)).coerceIn(0.05f, 0.95f),
                                    centerYNorm = (target.centerYNorm + p.y / (h * latestZoom)).coerceIn(0.05f, 0.95f),
                                    widthNorm = (target.widthNorm * z).coerceIn(0.08f, 0.95f),
                                    heightNorm = (target.heightNorm * z).coerceIn(0.06f, 0.95f),
                                    rotationDeg = (target.rotationDeg + r) % 360f
                                )
                                latestOnUpdateMark(updated)
                                ev.changes.forEach { it.consume() }
                                continue
                            } else if (pressedCount >= 2 && activeShapeId == null) {
                                val zoomDelta = ev.calculateZoom()
                                val panDelta = ev.calculatePan()
                                val nextZoom = (latestZoom * zoomDelta).coerceIn(1f, 5f)
                                val nextPan = clampDoodlePan(latestPan + panDelta, nextZoom, w, h)
                                latestOnZoomPan(nextZoom, nextPan)
                                ev.changes.forEach { it.consume() }
                                continue
                            }

                            val c = ev.changes.firstOrNull { it.pressed } ?: continue
                            val curNorm = containerToNormalizedImagePoint(c.position.x, c.position.y, w, h, latestZoom, latestPan)
                            val curImg = Offset(curNorm.x * w, curNorm.y * h)
                            if (curImg == prevTouchImg) continue
                            c.consume()

                            val target = activeShapeId?.let { id -> latestShapes.firstOrNull { it.id == id } }
                            if (target != null) {
                                when (mode) {
                                    MarkInteractionMode.DRAG_ROTATE_RESIZE -> {
                                        val cx = target.centerXNorm * w
                                        val cy = target.centerYNorm * h
                                        val prevVec = prevTouchImg - Offset(cx, cy)
                                        val nextVec = curImg - Offset(cx, cy)
                                        val prevLen = hypot(prevVec.x, prevVec.y).coerceAtLeast(12f)
                                        val nextLen = hypot(nextVec.x, nextVec.y).coerceAtLeast(12f)
                                        val ratio = (nextLen / prevLen).coerceIn(0.85f, 1.18f)
                                        val angPrev = atan2(prevVec.y, prevVec.x)
                                        val angNext = atan2(nextVec.y, nextVec.x)
                                        var deltaDeg = ((angNext - angPrev) * 180.0 / PI).toFloat()
                                        while (deltaDeg > 180f) deltaDeg -= 360f
                                        while (deltaDeg < -180f) deltaDeg += 360f
                                        latestOnUpdateMark(
                                            target.copy(
                                                widthNorm = (target.widthNorm * ratio).coerceIn(0.08f, 0.95f),
                                                heightNorm = (target.heightNorm * ratio).coerceIn(0.06f, 0.95f),
                                                rotationDeg = (target.rotationDeg + deltaDeg) % 360f
                                            )
                                        )
                                    }
                                    MarkInteractionMode.DRAG_MOVE -> {
                                        val dx = (curImg.x - prevTouchImg.x) / w
                                        val dy = (curImg.y - prevTouchImg.y) / h
                                        latestOnUpdateMark(
                                            target.copy(
                                                centerXNorm = (target.centerXNorm + dx).coerceIn(0.05f, 0.95f),
                                                centerYNorm = (target.centerYNorm + dy).coerceIn(0.05f, 0.95f)
                                            )
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                            prevTouchImg = curImg
                        }
                    }
                }
        )

        // 3. Eyedropper loupe
        val loupe = loupeOffset
        if (isEyedropperActive && loupe != null) {
            Box(
                modifier = Modifier
                    .offset {
                        val px = with(density) { 46.dp.toPx() }
                        IntOffset((loupe.x - px / 2f).roundToInt(), (loupe.y - px * 1.55f).roundToInt())
                    }
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(loupeColor))
                    .border(3.dp, Color.White, CircleShape)
                    .border(4.dp, Color.Black.copy(alpha = 0.4f), CircleShape)
            )
        }
    }
}

@Composable
fun DoodleMarkEditorPanel(
    subTab: DoodleMarkSubTab,
    activeBrush: DoodleBrushStyle,
    activeShapeType: MarkShapeType,
    activeColorArgb: Int,
    brushWidthNorm: Float,
    isEraserMode: Boolean,
    customTextPhrase: String,
    isEyedropperActive: Boolean,
    canUndoDoodle: Boolean,
    canRedoDoodle: Boolean,
    selectedMark: MarkShapeAnnotation?,
    onSelectSubTab: (DoodleMarkSubTab) -> Unit,
    onSelectBrush: (DoodleBrushStyle) -> Unit,
    onSelectShapeTile: (MarkShapeType) -> Unit,
    onSelectColor: (Int) -> Unit,
    onToggleEraser: (Boolean) -> Unit,
    onWidthChange: (Float) -> Unit,
    onToggleEyedropper: () -> Unit,
    onEditCustomTextPhrase: () -> Unit,
    onUndoDoodle: () -> Unit,
    onRedoDoodle: () -> Unit,
    onDeleteSelectedMark: (() -> Unit)?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF0284C7)
    var showColorWheelDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row A: Shared Color Picker Strip (Custom Wheel + Eyedropper + 12 Swatches + Undo/Redo)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color.Red, Color.Yellow, Color.Green,
                                    Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                )
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .clickable { showColorWheelDialog = true }
                )
            }
            item {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isEyedropperActive) accentBlue else colors.cardFill)
                        .border(1.dp, if (isEyedropperActive) accentBlue else colors.border, CircleShape)
                        .clickable(onClick = onToggleEyedropper),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Colorize,
                        contentDescription = "Eyedropper",
                        tint = if (isEyedropperActive) Color.White else colors.textPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            items(DOODLE_MARK_SWATCHES) { argb ->
                val sel = activeColorArgb == argb
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (sel) 2.5.dp else 1.dp,
                            color = if (sel) accentBlue else colors.border,
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(argb) }
                )
            }
        }

        // Row B: Brush/Eraser + Thickness Slider (or Mark Thickness + Delete)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (subTab == DoodleMarkSubTab.DOODLE) {
                Surface(
                    shape = CircleShape,
                    color = colors.cardFill,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(modifier = Modifier.padding(2.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (!isEraserMode) colors.primaryButtonFill else Color.Transparent)
                                .clickable { onToggleEraser(false) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Brush",
                                tint = if (!isEraserMode) colors.primaryButtonContent else colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isEraserMode) colors.primaryButtonFill else Color.Transparent)
                                .clickable { onToggleEraser(true) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Backspace,
                                contentDescription = "Eraser",
                                tint = if (isEraserMode) colors.primaryButtonContent else colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            } else if (selectedMark != null && onDeleteSelectedMark != null) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x22EF4444),
                    border = BorderStroke(1.dp, Color(0x66EF4444)),
                    modifier = Modifier.clickable(onClick = onDeleteSelectedMark)
                ) {
                    Text(
                        text = "Remove",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Slider(
                value = if (subTab == DoodleMarkSubTab.MARK) {
                    selectedMark?.strokeWidthNorm ?: brushWidthNorm
                } else {
                    brushWidthNorm
                },
                onValueChange = onWidthChange,
                valueRange = if (subTab == DoodleMarkSubTab.MARK) 0.005f..0.04f else 0.008f..0.065f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = accentBlue,
                    activeTrackColor = accentBlue,
                    inactiveTrackColor = colors.border
                )
            )

            if (subTab == DoodleMarkSubTab.DOODLE) {
                if (activeBrush == DoodleBrushStyle.CUSTOM_TEXT_PATH && !isEraserMode) {
                    Surface(
                        shape = CircleShape,
                        color = accentBlue.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentBlue),
                        modifier = Modifier.clickable(onClick = onEditCustomTextPhrase)
                    ) {
                        Text(
                            text = customTextPhrase.ifBlank { "Text..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
                IconButton(
                    enabled = canUndoDoodle,
                    onClick = onUndoDoodle,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo stroke",
                        tint = if (canUndoDoodle) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    enabled = canRedoDoodle,
                    onClick = onRedoDoodle,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo stroke",
                        tint = if (canRedoDoodle) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Row C: 8 Doodle Brushes OR 7 Mark Shapes Carousel
        when (subTab) {
            DoodleMarkSubTab.DOODLE -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(DoodleBrushStyle.entries, key = { it.name }) { brush ->
                        val selected = activeBrush == brush && !isEraserMode
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .width(72.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) accentBlue.copy(alpha = 0.16f) else colors.cardFill)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accentBlue else colors.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectBrush(brush) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                                val previewStroke = DoodleStroke(
                                    id = 77L,
                                    style = brush,
                                    colorArgb = if (brush == DoodleBrushStyle.PINK_HEARTS) 0xFFFB7185.toInt() else activeColorArgb,
                                    strokeWidthNorm = 0.16f,
                                    customText = "Abc",
                                    points = listOf(
                                        NormalizedPoint(0.12f, 0.68f),
                                        NormalizedPoint(0.38f, 0.30f),
                                        NormalizedPoint(0.66f, 0.70f),
                                        NormalizedPoint(0.88f, 0.34f)
                                    )
                                )
                                drawIntoCanvas { c ->
                                    DoodleMarkEngine.drawDoodleStrokesOnCanvas(
                                        canvas = c.nativeCanvas,
                                        width = size.width,
                                        height = size.height,
                                        strokes = listOf(previewStroke)
                                    )
                                }
                            }
                            Text(
                                text = brush.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (selected) accentBlue else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            DoodleMarkSubTab.MARK -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(MarkShapeType.entries, key = { it.name }) { shapeType ->
                        val selected = (selectedMark?.type ?: activeShapeType) == shapeType
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .width(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) accentBlue.copy(alpha = 0.16f) else colors.cardFill)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accentBlue else colors.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectShapeTile(shapeType) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Canvas(modifier = Modifier.size(width = 40.dp, height = 26.dp)) {
                                val preview = MarkShapeAnnotation(
                                    id = 1L,
                                    type = shapeType,
                                    colorArgb = activeColorArgb,
                                    strokeWidthNorm = 0.085f,
                                    centerXNorm = 0.5f,
                                    centerYNorm = 0.5f,
                                    widthNorm = 0.70f,
                                    heightNorm = 0.72f
                                )
                                drawIntoCanvas { c ->
                                    DoodleMarkEngine.drawMarkShapesOnCanvas(
                                        canvas = c.nativeCanvas,
                                        width = size.width,
                                        height = size.height,
                                        shapes = listOf(preview)
                                    )
                                }
                            }
                            Text(
                                text = shapeType.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (selected) accentBlue else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Row D: Footer ✕ | [Doodle | Mark] | ✓
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Discard Doodle", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Surface(
                shape = CircleShape,
                color = colors.cardFill,
                border = BorderStroke(1.dp, colors.border)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    DoodleMarkSubTab.entries.forEach { tab ->
                        val active = tab == subTab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.primaryButtonFill else Color.Transparent)
                                .clickable { onSelectSubTab(tab) }
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) colors.primaryButtonContent else colors.textSecondary
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onConfirm,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primaryButtonFill)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply Doodle", tint = colors.primaryButtonContent, modifier = Modifier.size(18.dp))
            }
        }
    }

    if (showColorWheelDialog) {
        var hue by remember { mutableFloatStateOf(200f) }
        var sat by remember { mutableFloatStateOf(0.85f) }
        var valBri by remember { mutableFloatStateOf(1f) }
        val pickedColor = Color.hsv(hue, sat, valBri)
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showColorWheelDialog = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Custom Color", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(pickedColor)
                            .border(2.dp, colors.border, CircleShape)
                    )
                    Text("Hue: ${hue.roundToInt()}°", color = colors.textSecondary, fontSize = 12.sp)
                    Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                    Text("Saturation: ${(sat * 100).roundToInt()}%", color = colors.textSecondary, fontSize = 12.sp)
                    Slider(value = sat, onValueChange = { sat = it }, valueRange = 0f..1f)
                    Text("Brightness: ${(valBri * 100).roundToInt()}%", color = colors.textSecondary, fontSize = 12.sp)
                    Slider(value = valBri, onValueChange = { valBri = it }, valueRange = 0.1f..1f)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSelectColor(pickedColor.toArgb())
                        showColorWheelDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) { Text("Use Color") }
            },
            dismissButton = {
                TextButton(onClick = { showColorWheelDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun CustomTextPathDialog(
    initialText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var draft by remember(initialText) { mutableStateOf(initialText) }
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        title = { Text("Custom Text Brush", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Type a short word or phrase to curve along your finger stroke:",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("e.g. Summer Vibes") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft.trim().ifBlank { "Glimpse" }) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun sampleBitmapPixel(bitmap: Bitmap?, xNorm: Float, yNorm: Float): Int {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
        return 0xFFFFFFFF.toInt()
    }
    val px = (xNorm * (bitmap.width - 1)).roundToInt().coerceIn(0, bitmap.width - 1)
    val py = (yNorm * (bitmap.height - 1)).roundToInt().coerceIn(0, bitmap.height - 1)
    return bitmap.getPixel(px, py)
}
