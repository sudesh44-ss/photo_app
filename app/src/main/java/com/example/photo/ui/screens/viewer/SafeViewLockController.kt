package com.example.photo.ui.screens.viewer

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

data class SafeViewGestureLockState(
    val allowGallerySwipe: Boolean,
    val allowDismissGesture: Boolean,
    val allowDetailsScroll: Boolean,
    val allowBackExit: Boolean,
    val allowPinchZoomAndPan: Boolean,
    val showStandardChrome: Boolean
)

/**
 * Pure unit-testable policy governing Safe-View Viewer Lock restrictions and pill timing.
 */
object SafeViewLockPolicy {
    const val PILL_AUTO_DIM_DELAY_MS: Long = 3_000L
    const val PILL_IDLE_ALPHA: Float = 0.35f
    const val PILL_ACTIVE_ALPHA: Float = 1.0f

    @Suppress("UNUSED_PARAMETER")
    fun shouldShowHeaderLockIcon(
        safeViewLockEnabled: Boolean,
        isViewerLocked: Boolean
    ): Boolean = false

    fun shouldShowMoreMenuLockOption(
        isRecycled: Boolean,
        isViewerLocked: Boolean
    ): Boolean = !isRecycled && !isViewerLocked

    fun resolveLockConstraints(isViewerLocked: Boolean): SafeViewGestureLockState =
        if (isViewerLocked) {
            SafeViewGestureLockState(
                allowGallerySwipe = false,
                allowDismissGesture = false,
                allowDetailsScroll = false,
                allowBackExit = false,
                allowPinchZoomAndPan = true,
                showStandardChrome = false
            )
        } else {
            SafeViewGestureLockState(
                allowGallerySwipe = true,
                allowDismissGesture = true,
                allowDetailsScroll = true,
                allowBackExit = true,
                allowPinchZoomAndPan = true,
                showStandardChrome = true
            )
        }
}

/**
 * In-app gesture lock helper for Safe-View Pass-Phone mode.
 * System lock-task screen pinning (`Activity.startLockTask`) is intentionally avoided so OEMs
 * (such as Vivo Funtouch OS) never display a duplicate system "Screen pinning" popup over
 * Glimpse's own Frosted Liquid Glass `Locked • Tap to Unlock` overlay.
 */
object SafeViewLockController {

    fun isInLockTaskMode(activity: Activity?): Boolean {
        if (activity == null) return false
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return runCatching {
            am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        }.getOrDefault(false)
    }

    @Suppress("UNUSED_PARAMETER")
    fun startLockTaskSafe(activity: Activity?): Boolean = false

    fun stopLockTaskSafe(activity: Activity?) {
        if (activity == null) return
        runCatching {
            if (isInLockTaskMode(activity)) {
                activity.stopLockTask()
            }
        }
    }
}

/**
 * Minimal Frosted Liquid Glass `🔒 Locked` pill anchored in the top-right corner when
 * Safe-View Lock is active (`100685.jpg`). Auto-dims after `3 seconds` and revives when tapped.
 */
@Composable
fun SafeViewLockedOverlayPill(
    visible: Boolean,
    revealToken: Int,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dimmed by remember(visible) { mutableStateOf(false) }
    val shakeOffsetDp = remember { Animatable(0f) }
    val density = LocalDensity.current

    LaunchedEffect(visible, revealToken) {
        if (visible) {
            dimmed = false
            if (revealToken > 1) {
                shakeOffsetDp.snapTo(0f)
                shakeOffsetDp.animateTo(6f, tween(45))
                shakeOffsetDp.animateTo(-6f, tween(45))
                shakeOffsetDp.animateTo(4f, tween(45))
                shakeOffsetDp.animateTo(0f, tween(45))
            }
            delay(SafeViewLockPolicy.PILL_AUTO_DIM_DELAY_MS)
            dimmed = true
        } else {
            dimmed = false
            shakeOffsetDp.snapTo(0f)
        }
    }

    val targetAlpha = if (dimmed) SafeViewLockPolicy.PILL_IDLE_ALPHA else SafeViewLockPolicy.PILL_ACTIVE_ALPHA
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(320),
        label = "safe_view_lock_pill_alpha"
    )

    val interactionSource = remember { MutableInteractionSource() }

    if (visible) {
        Box(
            modifier = modifier
                .zIndex(50f)
                .statusBarsPadding()
                .padding(top = 12.dp, end = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .graphicsLayer {
                        alpha = animatedAlpha
                        translationX = with(density) { shakeOffsetDp.value.dp.toPx() }
                    }
                    .clip(CircleShape)
                    .background(Color(0xE00D0F14))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.46f), Color.White.copy(alpha = 0.16f))
                        ),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = Color.White),
                        onClick = onUnlockClick
                    )
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked — Tap to Unlock",
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Locked • Tap to Unlock",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                )
            }
        }
    }
}

/**
 * Compact header circular Lock button (`LockOpen`) for initiating Safe-View Viewer Lock.
 */
@Composable
fun SafeViewLockHeaderButton(
    onClick: () -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isDark) Color(0x28FFFFFF) else Color(0x14000000)
    val borderColor = if (isDark) Color(0x36FFFFFF) else Color(0x1F000000)
    val fg = if (isDark) Color.White else Color(0xFF111111)
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LockOpen,
            contentDescription = "Safe-View Lock",
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Subtle brief warning pill shown if the recipient presses Back while Safe-View Lock is active.
 */
@Composable
fun SafeViewLockedPromptBanner(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(220)),
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 26.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xDE0E1016))
                .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.4f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Screen locked — Tap 🔒 Locked to unlock",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
