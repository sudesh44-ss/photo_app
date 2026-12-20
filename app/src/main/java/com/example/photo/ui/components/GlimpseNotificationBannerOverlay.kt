package com.example.photo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.db.dao.NotificationEntity
import com.example.photo.ui.screens.home.notificationVisualStyle
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * Pure deterministic animation & timing math for the top floating frosted glass pill banner
 * (`99961.jpg` -> `99962.jpg` -> `99963.jpg` -> `99966.jpg`).
 */
object NotificationBannerAnimationSpec {
    const val AUTO_DISMISS_DURATION_MS = 5_000L
    const val EXIT_ANIMATION_DURATION_MS = 260
    const val ENTER_ANIMATION_DURATION_MS = 240
    const val SWIPE_UP_DISMISS_THRESHOLD_DP = 24f
    const val EXIT_TARGET_SCALE = 0.72f
    const val BELL_PULSE_PEAK_SCALE = 1.18f

    fun computeExitAlpha(exitFraction: Float): Float =
        (1f - exitFraction.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    fun computeExitScale(exitFraction: Float): Float {
        val t = exitFraction.coerceIn(0f, 1f)
        return 1f + (EXIT_TARGET_SCALE - 1f) * t
    }

    fun computeExitTranslation(
        bannerCenterInRoot: Offset?,
        bellCenterInRoot: Offset?,
        containerWidthPx: Float,
        fallbackUpOffsetPx: Float,
        exitFraction: Float
    ): Offset {
        val t = exitFraction.coerceIn(0f, 1f)
        if (bannerCenterInRoot != null && bellCenterInRoot != null &&
            bannerCenterInRoot != Offset.Zero && bellCenterInRoot != Offset.Zero
        ) {
            return Offset(
                x = (bellCenterInRoot.x - bannerCenterInRoot.x) * t,
                y = (bellCenterInRoot.y - bannerCenterInRoot.y) * t
            )
        }
        return Offset(
            x = (containerWidthPx * 0.28f) * t,
            y = fallbackUpOffsetPx * t
        )
    }
}

/**
 * Global floating Frosted Liquid Glass Notification Pill Banner overlay (`99961.jpg` -> `99963.jpg`).
 * - Listens to [bannerEvents] from the Room-backed notification dispatcher across all tabs.
 * - Stays visible for 5000ms (pauses while held, dismisses immediately on `×` or swipe-up).
 * - Animates cleanly into the top-right Bell (`🔔`) icon while keeping the item unread in Notifications.
 */
@Composable
fun GlimpseNotificationBannerOverlay(
    bannerEvents: SharedFlow<NotificationEntity>,
    latestPopupNotification: NotificationEntity?,
    bellCenterInRoot: Offset?,
    suppressOverlay: Boolean,
    onOpenNotification: (NotificationEntity) -> Unit,
    onBannerSettledInBell: (NotificationEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var activeBanner by remember { mutableStateOf<NotificationEntity?>(null) }
    var lastDeliveredId by remember { mutableLongStateOf(-1L) }
    var isHoldingBanner by remember { mutableStateOf(false) }
    var isExitingToBell by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var bannerCenterInRoot by remember { mutableStateOf<Offset?>(null) }
    var remainingMs by remember(activeBanner?.id) {
        mutableLongStateOf(NotificationBannerAnimationSpec.AUTO_DISMISS_DURATION_MS)
    }

    val enterProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val latestBellCenter by rememberUpdatedState(bellCenterInRoot)
    val latestOnSettled by rememberUpdatedState(onBannerSettledInBell)
    val latestOnOpen by rememberUpdatedState(onOpenNotification)

    fun showBanner(entity: NotificationEntity) {
        if (entity.id > 0L && entity.id == lastDeliveredId && activeBanner?.id == entity.id) return
        lastDeliveredId = entity.id
        activeBanner = entity
        isHoldingBanner = false
        isExitingToBell = false
        dragOffsetY = 0f
        remainingMs = NotificationBannerAnimationSpec.AUTO_DISMISS_DURATION_MS
    }

    // Primary SharedFlow collector (works across Home, Categories, Search, Collections, Photos)
    LaunchedEffect(bannerEvents) {
        bannerEvents.collect { entity ->
            showBanner(entity)
        }
    }

    // Fallback sync for StateFlow popup if emitted while UI attaches
    LaunchedEffect(latestPopupNotification?.id) {
        val popup = latestPopupNotification ?: return@LaunchedEffect
        if (popup.id != lastDeliveredId) {
            showBanner(popup)
        }
    }

    // Smooth slide-down + fade-in entrance whenever a new banner becomes active
    LaunchedEffect(activeBanner?.id) {
        if (activeBanner != null) {
            exitProgress.snapTo(0f)
            enterProgress.snapTo(0f)
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = NotificationBannerAnimationSpec.ENTER_ANIMATION_DURATION_MS,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    fun triggerExitIntoBell() {
        val current = activeBanner ?: return
        if (isExitingToBell) return
        isExitingToBell = true
        scope.launch {
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = NotificationBannerAnimationSpec.EXIT_ANIMATION_DURATION_MS,
                    easing = FastOutSlowInEasing
                )
            )
            activeBanner = null
            isExitingToBell = false
            dragOffsetY = 0f
            latestOnSettled(current)
        }
    }

    // Exact 5000ms countdown, pausing smoothly while user holds finger on the pill
    LaunchedEffect(activeBanner?.id, isHoldingBanner, isExitingToBell, suppressOverlay) {
        if (activeBanner == null || isHoldingBanner || isExitingToBell || suppressOverlay) {
            return@LaunchedEffect
        }
        val stepMs = 50L
        while (remainingMs > 0L) {
            delay(stepMs)
            remainingMs = (remainingMs - stepMs).coerceAtLeast(0L)
        }
        triggerExitIntoBell()
    }

    val banner = activeBanner
    if (banner == null || suppressOverlay) return

    val swipeThresholdPx = remember(density) {
        with(density) { NotificationBannerAnimationSpec.SWIPE_UP_DISMISS_THRESHOLD_DP.dp.toPx() }
    }
    val enterSlideStartPx = remember(density) { with(density) { (-28).dp.toPx() } }
    val fallbackUpOffsetPx = remember(density) { with(density) { (-34).dp.toPx() } }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val containerWidthPx = constraints.maxWidth.toFloat()
        val (icon, accentColor) = notificationVisualStyle(banner.type)

        val pillBg = if (!isDark) {
            Color(0xFF1C1C1E).copy(alpha = 0.94f)
        } else {
            Color(0xFF121216).copy(alpha = 0.92f)
        }
        val pillBorderBrush = Brush.verticalGradient(
            colors = if (!isDark) {
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
            } else {
                listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f))
            }
        )

        val exitFrac = exitProgress.value
        val enterFrac = enterProgress.value
        val exitDelta = NotificationBannerAnimationSpec.computeExitTranslation(
            bannerCenterInRoot = bannerCenterInRoot,
            bellCenterInRoot = latestBellCenter,
            containerWidthPx = containerWidthPx,
            fallbackUpOffsetPx = fallbackUpOffsetPx,
            exitFraction = exitFrac
        )
        val combinedAlpha = enterFrac * NotificationBannerAnimationSpec.computeExitAlpha(exitFrac)
        val combinedScale = (0.94f + 0.06f * enterFrac) * NotificationBannerAnimationSpec.computeExitScale(exitFrac)
        val totalTranslationX = exitDelta.x
        val totalTranslationY = (1f - enterFrac) * enterSlideStartPx + dragOffsetY + exitDelta.y

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = pillBg,
            border = BorderStroke(1.dp, pillBorderBrush),
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached && !isExitingToBell) {
                        bannerCenterInRoot = coords.boundsInRoot().center
                    }
                }
                .graphicsLayer {
                    alpha = combinedAlpha
                    scaleX = combinedScale
                    scaleY = combinedScale
                    translationX = totalTranslationX
                    translationY = totalTranslationY
                }
                .pointerInput(banner.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        isHoldingBanner = true
                        var totalDy = 0f
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            val change = pressed.first()
                            val dy = change.position.y - change.previousPosition.y
                            totalDy += dy
                            if (totalDy < 0f) {
                                dragOffsetY = totalDy.coerceAtLeast(-swipeThresholdPx * 1.6f)
                            }
                            if (totalDy <= -swipeThresholdPx && !isExitingToBell) {
                                change.consume()
                                isHoldingBanner = false
                                triggerExitIntoBell()
                                return@awaitEachGesture
                            }
                        }
                        isHoldingBanner = false
                        if (!isExitingToBell) {
                            dragOffsetY = 0f
                        }
                    }
                }
                .clip(RoundedCornerShape(28.dp))
                .clickable(enabled = !isExitingToBell) {
                    activeBanner = null
                    isExitingToBell = false
                    latestOnOpen(banner)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Left Rounded Icon Badge (42.dp, 12.dp radius)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.20f))
                        .border(1.dp, accentColor.copy(alpha = 0.36f), RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Center Title + Subtitle
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = banner.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (banner.message.isNotBlank()) {
                        Text(
                            text = banner.message,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Right Close Button (×) -> immediate fly-to-bell dismiss
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable {
                            triggerExitIntoBell()
                        }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss notification",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
