package com.example.photo.ui.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure deterministic physics & visual interpolation helpers for interactive swipe-down dismiss
 * (`99940.jpg` -> `99943.jpg` -> `99946.jpg` -> `99949.jpg`).
 */
object SwipeDismissPhysics {
    const val FULL_PROGRESS_DISTANCE_DP = 320f
    const val COMMIT_DRAG_DISTANCE_DP = 130f
    const val COMMIT_VELOCITY_Y_PX_PER_SEC = 900f
    const val MIN_DRAG_SCALE = 0.48f
    const val MAX_DRAG_CORNER_DP = 18f
    const val TARGET_THUMB_CORNER_DP = 12f
    const val CHROME_FADE_END_PROGRESS = 0.35f

    fun computeDismissProgress(dragOffsetYPx: Float, fullDistancePx: Float): Float {
        if (fullDistancePx <= 0f) return 0f
        return (dragOffsetYPx / fullDistancePx).coerceIn(0f, 1f)
    }

    fun computeMediaScale(dismissProgress: Float): Float {
        val p = dismissProgress.coerceIn(0f, 1f)
        return 1f + (MIN_DRAG_SCALE - 1f) * p
    }

    fun computeDragCornerRadiusDp(dismissProgress: Float): Float {
        val p = dismissProgress.coerceIn(0f, 1f)
        return MAX_DRAG_CORNER_DP * p
    }

    /**
     * Maps `0f -> 1f` dismiss progress to backdrop alpha:
     * `1.0f` (`99940`) -> `0.65f` (`99943`) -> `0.25f` (`99946`) -> `0.0f` (`99949`).
     */
    fun computeBackdropAlpha(dismissProgress: Float): Float {
        val remaining = (1f - dismissProgress.coerceIn(0f, 1f))
        return remaining.pow(1.35f).coerceIn(0f, 1f)
    }

    fun computeChromeAlpha(dismissProgress: Float): Float {
        val p = dismissProgress.coerceIn(0f, 1f)
        return (1f - (p / CHROME_FADE_END_PROGRESS)).coerceIn(0f, 1f)
    }

    fun shouldCommitDismiss(
        dragOffsetYPx: Float,
        commitDistancePx: Float,
        velocityYPxPerSec: Float
    ): Boolean {
        if (dragOffsetYPx <= 0f) return false
        return dragOffsetYPx >= commitDistancePx || velocityYPxPerSec >= COMMIT_VELOCITY_Y_PX_PER_SEC
    }

    fun computeFittedRectInViewport(
        viewportBoundsInRoot: Rect,
        intrinsicSize: Size
    ): Rect {
        if (viewportBoundsInRoot.width <= 0f || viewportBoundsInRoot.height <= 0f) {
            return viewportBoundsInRoot
        }
        if (intrinsicSize.width <= 0f || intrinsicSize.height <= 0f) {
            return viewportBoundsInRoot
        }
        val imgAspect = intrinsicSize.width / intrinsicSize.height
        val boxAspect = viewportBoundsInRoot.width / viewportBoundsInRoot.height
        val drawnW = if (imgAspect > boxAspect) viewportBoundsInRoot.width else viewportBoundsInRoot.height * imgAspect
        val drawnH = if (imgAspect > boxAspect) viewportBoundsInRoot.width / imgAspect else viewportBoundsInRoot.height
        val left = viewportBoundsInRoot.left + (viewportBoundsInRoot.width - drawnW) * 0.5f
        val top = viewportBoundsInRoot.top + (viewportBoundsInRoot.height - drawnH) * 0.5f
        return Rect(left, top, left + drawnW, top + drawnH)
    }

    fun computeTransformedRect(
        restRect: Rect,
        dragOffset: Offset,
        scale: Float
    ): Rect {
        val scaledW = restRect.width * scale
        val scaledH = restRect.height * scale
        val cx = restRect.center.x + dragOffset.x
        val cy = restRect.center.y + dragOffset.y
        return Rect(
            left = cx - scaledW * 0.5f,
            top = cy - scaledH * 0.5f,
            right = cx + scaledW * 0.5f,
            bottom = cy + scaledH * 0.5f
        )
    }

    fun lerpRect(start: Rect, end: Rect, fraction: Float): Rect {
        val t = fraction.coerceIn(0f, 1f)
        val cx = start.center.x + (end.center.x - start.center.x) * t
        val cy = start.center.y + (end.center.y - start.center.y) * t
        val w = start.width + (end.width - start.width) * t
        val h = start.height + (end.height - start.height) * t
        return Rect(
            left = cx - w * 0.5f,
            top = cy - h * 0.5f,
            right = cx + w * 0.5f,
            bottom = cy + h * 0.5f
        )
    }

    fun isBoundsVisibleInContainer(
        bounds: Rect?,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Boolean {
        if (bounds == null || containerWidthPx <= 0f || containerHeightPx <= 0f) return false
        if (bounds.width <= 0f || bounds.height <= 0f) return false
        return bounds.right > 0f &&
            bounds.left < containerWidthPx &&
            bounds.bottom > 0f &&
            bounds.top < containerHeightPx
    }
}

@Immutable
data class FlyBackVisualSnapshot(
    val model: Any?,
    val contentDescription: String,
    val startRectInRoot: Rect,
    val startCornerDp: Float,
    val targetBoundsInRoot: Rect?,
    val startBackdropAlpha: Float
)

@Stable
class SwipeToDismissController(
    private val densityScale: Float
) {
    var dragOffsetX by mutableFloatStateOf(0f)
        internal set
    var dragOffsetY by mutableFloatStateOf(0f)
        internal set
    var isDragging by mutableStateOf(false)
        internal set
    var isAnimating by mutableStateOf(false)
        internal set
    var activeFlyBack by mutableStateOf<FlyBackVisualSnapshot?>(null)
        internal set
    var flyBackProgress by mutableFloatStateOf(0f)
        internal set
    var flyBackFadeAlpha by mutableFloatStateOf(1f)
        internal set
    var viewportBoundsInRoot by mutableStateOf(Rect.Zero)
        internal set

    private val fullDistancePx: Float get() = SwipeDismissPhysics.FULL_PROGRESS_DISTANCE_DP * densityScale
    private val commitDistancePx: Float get() = SwipeDismissPhysics.COMMIT_DRAG_DISTANCE_DP * densityScale

    val dismissProgress: Float
        get() = SwipeDismissPhysics.computeDismissProgress(dragOffsetY, fullDistancePx)

    val mediaScale: Float
        get() = SwipeDismissPhysics.computeMediaScale(dismissProgress)

    val mediaCornerDp: Float
        get() = SwipeDismissPhysics.computeDragCornerRadiusDp(dismissProgress)

    val backdropAlpha: Float
        get() {
            val fly = activeFlyBack ?: return SwipeDismissPhysics.computeBackdropAlpha(dismissProgress)
            val fadeFactor = (1f - (flyBackProgress * 1.35f)).coerceIn(0f, 1f)
            return (fly.startBackdropAlpha * fadeFactor).coerceIn(0f, 1f)
        }

    val chromeAlpha: Float
        get() = if (activeFlyBack != null) 0f else SwipeDismissPhysics.computeChromeAlpha(dismissProgress)

    val isInteractingOrDismissing: Boolean
        get() = isDragging || isAnimating || activeFlyBack != null || dragOffsetY > 0.5f

    internal fun shouldCommit(velocityY: Float): Boolean =
        SwipeDismissPhysics.shouldCommitDismiss(dragOffsetY, commitDistancePx, velocityY)
}

/**
 * Interactive Google Photos-style swipe-down-to-minimize & thumbnail fly-back host container.
 * - Tracks 1-finger downward drag (`scale <= 1.02f`) via [PointerEventPass.Initial] without
 *   interfering with pinch-to-zoom, horizontal paging, or upward swipe to reveal info panels.
 * - Renders the dragged/flying photo in unclipped root coordinates above top/bottom chrome while
 *   fading backdrop (`alpha: 1f -> 0f`) and chrome (`0f..0.35f`), then either springs back full
 *   screen or flies directly into [targetBounds] (`99940.jpg` -> `99949.jpg`).
 */
@Composable
fun SwipeToDismissMediaContainer(
    backdropColor: Color,
    isGestureAllowed: () -> Boolean,
    getActiveMediaKey: () -> String,
    getActiveMediaModel: () -> Any?,
    getActiveMediaDescription: () -> String,
    getActiveIntrinsicSize: () -> Size,
    onDismissComplete: () -> Unit,
    modifier: Modifier = Modifier,
    boundsRegistry: ThumbnailBoundsRegistry? = LocalThumbnailBoundsRegistry.current,
    content: @Composable (
        controller: SwipeToDismissController,
        gestureModifier: Modifier,
        viewportTrackerModifier: Modifier
    ) -> Unit
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(density) { SwipeToDismissController(density.density) }

    val latestIsGestureAllowed by rememberUpdatedState(isGestureAllowed)
    val latestGetMediaKey by rememberUpdatedState(getActiveMediaKey)
    val latestGetMediaModel by rememberUpdatedState(getActiveMediaModel)
    val latestGetDescription by rememberUpdatedState(getActiveMediaDescription)
    val latestGetIntrinsicSize by rememberUpdatedState(getActiveIntrinsicSize)
    val latestOnDismissComplete by rememberUpdatedState(onDismissComplete)
    val latestRegistry by rememberUpdatedState(boundsRegistry)

    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }

    fun currentRestPhotoRect(): Rect {
        val viewportRect = controller.viewportBoundsInRoot.takeIf { it.width > 0f && it.height > 0f }
            ?: Rect(
                rootOriginInRoot.x,
                rootOriginInRoot.y,
                rootOriginInRoot.x + containerWidthPx,
                rootOriginInRoot.y + containerHeightPx
            )
        return SwipeDismissPhysics.computeFittedRectInViewport(
            viewportBoundsInRoot = viewportRect,
            intrinsicSize = latestGetIntrinsicSize()
        )
    }

    fun snapBackToFullScreen() {
        if (controller.isAnimating) return
        scope.launch {
            controller.isAnimating = true
            val animX = Animatable(controller.dragOffsetX)
            val animY = Animatable(controller.dragOffsetY)
            val spec = spring<Float>(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
            coroutineScope {
                launch { animX.animateTo(0f, spec) { controller.dragOffsetX = value } }
                launch { animY.animateTo(0f, spec) { controller.dragOffsetY = value } }
            }
            controller.dragOffsetX = 0f
            controller.dragOffsetY = 0f
            controller.isDragging = false
            controller.isAnimating = false
        }
    }

    fun commitDismissFlyBack() {
        if (controller.isAnimating || controller.activeFlyBack != null) return
        val curRect = SwipeDismissPhysics.computeTransformedRect(
            restRect = currentRestPhotoRect(),
            dragOffset = Offset(controller.dragOffsetX, controller.dragOffsetY),
            scale = controller.mediaScale
        )
        val rawTarget = latestRegistry?.getBounds(latestGetMediaKey())
        val visibleTarget = if (
            SwipeDismissPhysics.isBoundsVisibleInContainer(
                bounds = rawTarget,
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx
            )
        ) {
            rawTarget
        } else {
            null
        }

        val snapshot = FlyBackVisualSnapshot(
            model = latestGetMediaModel(),
            contentDescription = latestGetDescription(),
            startRectInRoot = curRect,
            startCornerDp = controller.mediaCornerDp,
            targetBoundsInRoot = visibleTarget,
            startBackdropAlpha = controller.backdropAlpha
        )
        controller.activeFlyBack = snapshot
        controller.flyBackProgress = 0f
        controller.flyBackFadeAlpha = 1f
        controller.isDragging = false

        scope.launch {
            controller.isAnimating = true
            val progressAnim = Animatable(0f)
            if (visibleTarget != null) {
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = 420f
                    )
                ) {
                    controller.flyBackProgress = value
                }
            } else {
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 180)
                ) {
                    controller.flyBackProgress = value
                    controller.flyBackFadeAlpha = (1f - value).coerceIn(0f, 1f)
                }
            }
            latestOnDismissComplete()
        }
    }

    val gestureModifier = Modifier.pointerInput(controller) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!latestIsGestureAllowed() || controller.isAnimating || controller.activeFlyBack != null) {
                return@awaitEachGesture
            }

            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            var totalDx = 0f
            var totalDy = 0f
            var lockedDismiss = false
            var cancelled = false

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break

                if (pressed.size > 1 || !latestIsGestureAllowed()) {
                    cancelled = true
                    if (lockedDismiss) {
                        controller.isDragging = false
                        snapBackToFullScreen()
                    }
                    break
                }

                val change: PointerInputChange = pressed.first()
                val delta = change.position - change.previousPosition
                totalDx += delta.x
                totalDy += delta.y
                velocityTracker.addPosition(change.uptimeMillis, change.position)

                if (!lockedDismiss) {
                    val dist = sqrt(totalDx * totalDx + totalDy * totalDy)
                    if (dist > touchSlop) {
                        if (totalDy > 0f && abs(totalDy) > abs(totalDx) * 1.15f) {
                            lockedDismiss = true
                            controller.isDragging = true
                            change.consume()
                            controller.dragOffsetX = totalDx
                            controller.dragOffsetY = totalDy.coerceAtLeast(0f)
                        } else {
                            return@awaitEachGesture
                        }
                    }
                } else {
                    change.consume()
                    controller.dragOffsetX += delta.x
                    controller.dragOffsetY = (controller.dragOffsetY + delta.y).coerceAtLeast(0f)
                }
            }

            if (lockedDismiss && !cancelled) {
                controller.isDragging = false
                val velocityY = velocityTracker.calculateVelocity().y
                if (controller.shouldCommit(velocityY)) {
                    commitDismissFlyBack()
                } else {
                    snapBackToFullScreen()
                }
            }
        }
    }

    val viewportTrackerModifier = Modifier.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            controller.viewportBoundsInRoot = coords.boundsInRoot()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val b = coords.boundsInRoot()
                    rootOriginInRoot = Offset(b.left, b.top)
                }
            }
            // Prevent clicks inside transparent viewer overlay from bleeding into grid thumbnails behind it
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        containerWidthPx = constraints.maxWidth.toFloat()
        containerHeightPx = constraints.maxHeight.toFloat()

        // Progressive Scrim Backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor.copy(alpha = controller.backdropAlpha))
        )

        // Viewer Content (Chrome fades over 0f..0.35f; pager media hides when floating card is active)
        Box(modifier = Modifier.fillMaxSize()) {
            content(controller, gestureModifier, viewportTrackerModifier)
        }

        // Unclipped Root-Coordinate Floating Card during Drag & Thumbnail Fly-Back
        val activeFly = controller.activeFlyBack
        if (activeFly != null) {
            val targetRect = activeFly.targetBoundsInRoot ?: run {
                val centerX = rootOriginInRoot.x + containerWidthPx * 0.5f
                val centerY = rootOriginInRoot.y + containerHeightPx * 0.5f
                val w = activeFly.startRectInRoot.width * 0.35f
                val h = activeFly.startRectInRoot.height * 0.35f
                Rect(centerX - w * 0.5f, centerY - h * 0.5f, centerX + w * 0.5f, centerY + h * 0.5f)
            }
            val currentRect = SwipeDismissPhysics.lerpRect(
                start = activeFly.startRectInRoot,
                end = targetRect,
                fraction = controller.flyBackProgress
            )
            val cornerDp = if (activeFly.targetBoundsInRoot != null) {
                activeFly.startCornerDp + (SwipeDismissPhysics.TARGET_THUMB_CORNER_DP - activeFly.startCornerDp) * controller.flyBackProgress
            } else {
                activeFly.startCornerDp
            }
            val relX = (currentRect.left - rootOriginInRoot.x).roundToInt()
            val relY = (currentRect.top - rootOriginInRoot.y).roundToInt()
            val widthDp = with(density) { currentRect.width.coerceAtLeast(1f).toDp() }
            val heightDp = with(density) { currentRect.height.coerceAtLeast(1f).toDp() }

            if (activeFly.model != null) {
                FloatingMediaCardImage(
                    context = context,
                    model = activeFly.model,
                    contentDescription = activeFly.contentDescription,
                    modifier = Modifier
                        .offset { IntOffset(relX, relY) }
                        .size(width = widthDp, height = heightDp)
                        .graphicsLayer { alpha = controller.flyBackFadeAlpha }
                        .clip(RoundedCornerShape(cornerDp.dp))
                )
            }
        } else if (controller.isInteractingOrDismissing) {
            val dragRect = SwipeDismissPhysics.computeTransformedRect(
                restRect = currentRestPhotoRect(),
                dragOffset = Offset(controller.dragOffsetX, controller.dragOffsetY),
                scale = controller.mediaScale
            )
            val relX = (dragRect.left - rootOriginInRoot.x).roundToInt()
            val relY = (dragRect.top - rootOriginInRoot.y).roundToInt()
            val widthDp = with(density) { dragRect.width.coerceAtLeast(1f).toDp() }
            val heightDp = with(density) { dragRect.height.coerceAtLeast(1f).toDp() }
            val dragModel = latestGetMediaModel()
            if (dragModel != null) {
                FloatingMediaCardImage(
                    context = context,
                    model = dragModel,
                    contentDescription = latestGetDescription(),
                    modifier = Modifier
                        .offset { IntOffset(relX, relY) }
                        .size(width = widthDp, height = heightDp)
                        .clip(RoundedCornerShape(controller.mediaCornerDp.dp))
                )
            }
        }
    }
}

@Composable
private fun FloatingMediaCardImage(
    context: Context,
    model: Any,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val request = remember(model) {
        ImageRequest.Builder(context)
            .data(model)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = AppImageLoader.get(context),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
