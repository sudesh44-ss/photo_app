package com.example.photo.ui.screens.viewer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pre-allocated mutable particle slot used by the 120fps magnetic collector physics loop
 * so zero Kotlin objects are allocated per frame.
 */
class MagneticHeartParticle {
    var spawned: Boolean = false
    var active: Boolean = false
    var absorbed: Boolean = false
    var isHeart: Boolean = true
    var xPx: Float = 0f
    var yPx: Float = 0f
    var vxPxPerSec: Float = 0f
    var vyPxPerSec: Float = 0f
    var sizeDp: Float = 8f
    var swayFreq: Float = 2f
    var swayAmpDp: Float = 10f
    var rotationDeg: Float = 0f
    var spawnTimeMs: Float = 0f
    var ageSec: Float = 0f
    var scale: Float = 1f
    var alpha: Float = 0f
    var absorbFlash: Float = 0f
    var absorbX: Float = 0f
    var absorbY: Float = 0f
}

@Immutable
data class MagneticForceVector(
    val fx: Float,
    val fy: Float
)

/**
 * Pure mathematical vector field, spring-slide coordinates, and symplectic Euler
 * magnetic particle integrator for [HeartCollectorDock].
 */
object HeartCollectorMath {
    const val DOCK_WIDTH_DP = 72f
    const val DOCK_HEIGHT_DP = 42f
    const val DOCK_CORNER_RADIUS_DP = 21f
    const val DOCK_END_PADDING_DP = 6f
    const val DOCK_SLIDE_IN_X_OFFSET_FROM_RIGHT_DP = 78f // screenWidth - 78.dp
    const val DOCK_HALF_TUCK_X_OFFSET_FROM_RIGHT_DP = 12f // screenWidth - 12.dp
    const val ABSORPTION_RADIUS_DP = 32f
    const val AUTO_TUCK_DELAY_MS = 2_000L
    const val TUCK_ANIMATION_MS = 380
    const val SLIDE_SPRING_DAMPING = 0.65f
    const val SLIDE_SPRING_STIFFNESS = 300f

    const val GRAVITY_CONSTANT_G = 1.95e8f
    const val PARTICLE_MASS_PRODUCT = 1f
    const val SOFTENING_EPSILON_DP_SQ = 3_800f
    const val MIN_FLIGHT_BEFORE_ABSORB_SEC = 0.16f

    /**
     * Exact resting center in root pixel coordinates for the lower-right Heart Collector capsule
     * (`X = screenWidth - 78.dp + dockWidth/2`, `Y = screenHeight - bottomPadding - dockHeight/2`).
     */
    fun computeDockRestingCenterPx(
        screenWidthPx: Float,
        screenHeightPx: Float,
        density: Float,
        bottomPaddingDp: Float
    ): Offset {
        val dockW = DOCK_WIDTH_DP * density
        val dockH = DOCK_HEIGHT_DP * density
        val restingLeft = (screenWidthPx - DOCK_SLIDE_IN_X_OFFSET_FROM_RIGHT_DP * density)
            .coerceAtLeast(0f)
        val centerX = restingLeft + dockW * 0.5f
        val centerY = (screenHeightPx - bottomPaddingDp * density - dockH * 0.5f)
            .coerceIn(dockH, (screenHeightPx - dockH * 0.5f).coerceAtLeast(dockH))
        return Offset(centerX, centerY)
    }

    /**
     * Computes inverse-square magnetic vector attraction force in density-independent units:
     * `F_pull = G * (M * m) / (||r||^2 + epsilon) * r_hat`
     */
    fun computeMagneticPullForceDp(
        particleXdp: Float,
        particleYdp: Float,
        dockXdp: Float,
        dockYdp: Float,
        gravityG: Float = GRAVITY_CONSTANT_G,
        massProduct: Float = PARTICLE_MASS_PRODUCT,
        epsilonDpSq: Float = SOFTENING_EPSILON_DP_SQ
    ): MagneticForceVector {
        val rx = dockXdp - particleXdp
        val ry = dockYdp - particleYdp
        val distSq = rx * rx + ry * ry
        val dist = sqrt(distSq)
        if (dist < 1e-4f) return MagneticForceVector(0f, 0f)
        val mag = (gravityG * massProduct) / (distSq + epsilonDpSq)
        val invDist = 1f / dist
        return MagneticForceVector(
            fx = mag * rx * invDist,
            fy = mag * ry * invDist
        )
    }

    /**
     * Resets all pre-allocated [MagneticHeartParticle] slots to match [specs] emitted at [origin].
     */
    fun initializeParticles(
        slots: Array<MagneticHeartParticle>,
        specs: List<NeonHeartParticleSpec>,
        origin: Offset,
        density: Float
    ) {
        val count = minOf(slots.size, specs.size)
        for (i in 0 until count) {
            val spec = specs[i]
            val slot = slots[i]
            val speedPx = spec.upwardSpeedPxPerSec * (0.85f + 0.15f * (density / 3f).coerceIn(0.75f, 1.35f))
            slot.spawned = false
            slot.active = false
            slot.absorbed = false
            slot.isHeart = spec.isHeart
            slot.xPx = origin.x
            slot.yPx = origin.y
            slot.vxPxPerSec = cos(spec.angleRad) * speedPx
            slot.vyPxPerSec = sin(spec.angleRad) * speedPx
            slot.sizeDp = spec.sizeDp
            slot.swayFreq = spec.swayFreq
            slot.swayAmpDp = spec.swayAmpDp
            slot.rotationDeg = spec.rotationDeg
            slot.spawnTimeMs = spec.spawnTimeMs
            slot.ageSec = 0f
            slot.scale = 1f
            slot.alpha = 0f
            slot.absorbFlash = 0f
            slot.absorbX = origin.x
            slot.absorbY = origin.y
        }
        for (i in count until slots.size) {
            slots[i].spawned = false
            slots[i].active = false
            slots[i].absorbed = true
            slots[i].alpha = 0f
            slots[i].absorbFlash = 0f
        }
    }

    /**
     * Advances a single particle one frame (`dtSec`) under the magnetic vector pull toward
     * `(dockCenterXPx, dockCenterYPx)`. Returns `true` on the exact frame the particle is absorbed.
     */
    fun stepMagneticParticle(
        slot: MagneticHeartParticle,
        origin: Offset,
        dockCenterXPx: Float,
        dockCenterYPx: Float,
        density: Float,
        elapsedMs: Float,
        dtSec: Float
    ): Boolean {
        val safeDensity = density.coerceAtLeast(0.75f)
        val dt = dtSec.coerceIn(0f, 0.05f)

        if (!slot.spawned) {
            if (elapsedMs < slot.spawnTimeMs) return false
            slot.spawned = true
            slot.active = true
            slot.xPx = origin.x
            slot.yPx = origin.y
            slot.ageSec = 0f
        }

        if (slot.absorbed) {
            if (slot.absorbFlash > 0f) {
                slot.absorbFlash = (slot.absorbFlash - dt * 4.5f).coerceAtLeast(0f)
            }
            return false
        }

        if (!slot.active || dt <= 0f) return false

        slot.ageSec += dt
        val xDp = slot.xPx / safeDensity
        val yDp = slot.yPx / safeDensity
        val dockXdp = dockCenterXPx / safeDensity
        val dockYdp = dockCenterYPx / safeDensity

        val rxPx = dockCenterXPx - slot.xPx
        val ryPx = dockCenterYPx - slot.yPx
        val distPx = hypot(rxPx, ryPx)
        val absorbRadiusPx = ABSORPTION_RADIUS_DP * safeDensity

        if (distPx <= absorbRadiusPx && slot.ageSec >= MIN_FLIGHT_BEFORE_ABSORB_SEC) {
            slot.absorbed = true
            slot.active = false
            slot.alpha = 0f
            slot.scale = 0.2f
            slot.absorbFlash = 1f
            slot.absorbX = slot.xPx
            slot.absorbY = slot.yPx
            return true
        }

        // Smoothly ramp magnetic capture so upward bloom occurs first (~0..180ms after spawn)
        // before pulling gracefully into a curved orbital trajectory toward the collector dock.
        val captureRamp = ((slot.ageSec - 0.07f) / 0.24f).coerceIn(0.18f, 1f)
        val forceDp = computeMagneticPullForceDp(
            particleXdp = xDp,
            particleYdp = yDp,
            dockXdp = dockXdp,
            dockYdp = dockYdp
        )
        val axPx = forceDp.fx * safeDensity * captureRamp
        val ayPx = forceDp.fy * safeDensity * captureRamp

        slot.vxPxPerSec += axPx * dt
        slot.vyPxPerSec += ayPx * dt

        // Velocity damping + progressive homing assist past 420ms flight so all particles
        // finish curving into the dock within ~1,100ms regardless of screen aspect ratio.
        val damping = exp(-2.5f * dt)
        slot.vxPxPerSec *= damping
        slot.vyPxPerSec *= damping

        if (slot.ageSec > 0.34f && distPx > 1f) {
            val homingSpeed = (440f + (slot.ageSec - 0.34f) * 950f) * safeDensity
            val targetVx = (rxPx / distPx) * homingSpeed
            val targetVy = (ryPx / distPx) * homingSpeed
            val steerBlend = ((slot.ageSec - 0.34f) / 0.42f).coerceIn(0f, 1f) * (dt * 6.5f).coerceAtMost(0.45f)
            slot.vxPxPerSec += (targetVx - slot.vxPxPerSec) * steerBlend
            slot.vyPxPerSec += (targetVy - slot.vyPxPerSec) * steerBlend
        }

        // Subtle organic lateral sway during early bloom that diminishes near dock
        val swayFade = (distPx / (absorbRadiusPx * 4f)).coerceIn(0f, 1f)
        val swayVx = cos(slot.ageSec * slot.swayFreq * PI.toFloat()) *
            (slot.swayAmpDp * safeDensity * 1.4f * swayFade)

        slot.xPx += (slot.vxPxPerSec + swayVx) * dt
        slot.yPx += slot.vyPxPerSec * dt

        // Check capture threshold again after stepping so fast particles never overshoot past 32.dp
        val newRx = dockCenterXPx - slot.xPx
        val newRy = dockCenterYPx - slot.yPx
        val newDistPx = hypot(newRx, newRy)
        if (newDistPx <= absorbRadiusPx && slot.ageSec >= MIN_FLIGHT_BEFORE_ABSORB_SEC) {
            slot.absorbed = true
            slot.active = false
            slot.alpha = 0f
            slot.scale = 0.2f
            slot.absorbFlash = 1f
            slot.absorbX = slot.xPx
            slot.absorbY = slot.yPx
            return true
        }

        val spawnAlpha = (slot.ageSec / 0.08f).coerceIn(0f, 1f)
        val proximityZone = absorbRadiusPx * 2.2f
        val approachFactor = if (newDistPx < proximityZone) {
            ((newDistPx - absorbRadiusPx * 0.55f) / (proximityZone - absorbRadiusPx * 0.55f))
                .coerceIn(0.28f, 1f)
        } else {
            1f
        }
        slot.scale = approachFactor
        slot.alpha = spawnAlpha * approachFactor
        return false
    }
}

/**
 * Shared coordinator connecting particle emitters (`NeonHeartRippleOverlay`) with
 * the lower-right Frosted Liquid Glass `HeartCollectorDock`.
 */
@Stable
class HeartCollectorState {
    var reactionCount by mutableIntStateOf(0)
        private set

    var isDockVisible by mutableStateOf(false)
        internal set

    var isTuckingOut by mutableStateOf(false)
        internal set

    var activeBurstToken by mutableIntStateOf(0)
        private set

    var absorptionPopToken by mutableIntStateOf(0)
        private set

    var absorptionRippleToken by mutableIntStateOf(0)
        private set

    var lastParticleAbsorbedUptimeMs by mutableLongStateOf(0L)
        private set

    var dockCenterInRoot by mutableStateOf<Offset?>(null)
        internal set

    private var countedBurstToken: Int = 0

    fun beginBurst(token: Int) {
        if (token <= 0) return
        activeBurstToken = token
        isDockVisible = true
        isTuckingOut = false
        lastParticleAbsorbedUptimeMs = android.os.SystemClock.uptimeMillis()
    }

    fun onParticleAbsorbed(burstToken: Int, nowUptimeMs: Long = android.os.SystemClock.uptimeMillis()) {
        if (!isDockVisible) {
            isDockVisible = true
        }
        isTuckingOut = false
        lastParticleAbsorbedUptimeMs = nowUptimeMs
        absorptionRippleToken += 1
        if (burstToken > 0 && burstToken != countedBurstToken) {
            countedBurstToken = burstToken
            reactionCount += 1
            absorptionPopToken += 1
        }
    }

    internal fun resetAfterAutoTuck() {
        isDockVisible = false
        isTuckingOut = false
        reactionCount = 0
        countedBurstToken = 0
    }
}

@Composable
fun rememberHeartCollectorState(): HeartCollectorState {
    return remember { HeartCollectorState() }
}

/**
 * Interactive **Frosted Liquid Glass Heart Collector Capsule (`~72.dp × 42.dp`, `CornerRadius(21.dp)`)**:
 * - Slides in from right edge (`X = screenWidth` -> `screenWidth - 78.dp`) via bouncy spring
 *   (`dampingRatio = 0.65f, stiffness = 300f`).
 * - Pulses with expanding neon-pink concentric glow ripple (`#FF4D94 -> #FF99C2`) +
 *   `1.0x -> 1.15x -> 1.0x` scale pop + `TextHandleMove` haptic when absorbing magnetic particles.
 * - Auto-tucks toward the right edge (`X -> screenWidth - 12.dp`) and fades away cleanly
 *   `2.0 seconds` after the last particle is absorbed.
 * - Strictly pass-through (`no clickable / no touch consumption`) so playback and scrolling stay unobstructed.
 */
@Composable
fun HeartCollectorDock(
    state: HeartCollectorState,
    bottomPaddingDp: Int = 84,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val slideDistancePx = with(density) {
        (HeartCollectorMath.DOCK_SLIDE_IN_X_OFFSET_FROM_RIGHT_DP + 24f).dp.toPx()
    }
    val halfTuckTranslationPx = with(density) {
        (HeartCollectorMath.DOCK_SLIDE_IN_X_OFFSET_FROM_RIGHT_DP -
            HeartCollectorMath.DOCK_HALF_TUCK_X_OFFSET_FROM_RIGHT_DP).dp.toPx()
    }

    val slideOffsetPx = remember { Animatable(slideDistancePx) }
    val dockAlpha = remember { Animatable(0f) }
    val dockScale = remember { Animatable(1f) }

    // Pre-allocated timestamps for up to 5 concurrent neon glow ripples around the dock
    val rippleSlots = remember { LongArray(5) { -1L } }
    val rippleCursor = remember { mutableIntStateOf(0) }
    val rippleFrameClock = remember { Animatable(0f) }
    val heartIconPath = remember { Path() }
    val heartHighlightPath = remember { Path() }

    // Slide-In (`0..250ms`) & Auto-Tuck (`2,000ms` after last particle absorbed)
    LaunchedEffect(state.isDockVisible, state.activeBurstToken, state.lastParticleAbsorbedUptimeMs) {
        if (!state.isDockVisible) {
            state.dockCenterInRoot = null
            return@LaunchedEffect
        }

        state.isTuckingOut = false
        launch {
            dockAlpha.animateTo(1f, tween(160))
        }
        slideOffsetPx.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = HeartCollectorMath.SLIDE_SPRING_DAMPING,
                stiffness = HeartCollectorMath.SLIDE_SPRING_STIFFNESS
            )
        )

        // Hold cleanly until 2.0 seconds pass with no new absorbed particles
        while (true) {
            val idleMs = android.os.SystemClock.uptimeMillis() - state.lastParticleAbsorbedUptimeMs
            val remaining = HeartCollectorMath.AUTO_TUCK_DELAY_MS - idleMs
            if (remaining <= 0L) break
            delay(remaining)
        }

        // Phase 4: Auto-tuck toward right edge (`X -> screenWidth - 12.dp`) + gentle fade out
        state.isTuckingOut = true
        val fadeJob = launch {
            dockAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(HeartCollectorMath.TUCK_ANIMATION_MS, easing = FastOutSlowInEasing)
            )
        }
        slideOffsetPx.animateTo(
            targetValue = halfTuckTranslationPx,
            animationSpec = tween(HeartCollectorMath.TUCK_ANIMATION_MS, easing = FastOutSlowInEasing)
        )
        fadeJob.join()
        slideOffsetPx.snapTo(slideDistancePx)
        state.resetAfterAutoTuck()
    }

    // Absorption Scale Pop (`1.0x -> 1.15x -> 1.0x`) + Haptic Pop
    LaunchedEffect(state.absorptionPopToken) {
        if (state.absorptionPopToken <= 0) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        dockScale.animateTo(1.15f, tween(durationMillis = 85, easing = FastOutSlowInEasing))
        dockScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f)
        )
    }

    // Concentric Neon-Pink Glow Ripple Trigger on every absorbed particle
    LaunchedEffect(state.absorptionRippleToken) {
        if (state.absorptionRippleToken <= 0) return@LaunchedEffect
        val idx = rippleCursor.intValue % rippleSlots.size
        rippleCursor.intValue = idx + 1
        rippleSlots[idx] = android.os.SystemClock.uptimeMillis()
        rippleFrameClock.snapTo(0f)
        rippleFrameClock.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = LinearEasing)
        )
    }

    if (!state.isDockVisible && dockAlpha.value <= 0.01f) return

    val displayedCount = state.reactionCount.coerceAtLeast(1)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(
                    end = HeartCollectorMath.DOCK_END_PADDING_DP.dp,
                    bottom = bottomPaddingDp.dp
                )
                .graphicsLayer {
                    translationX = slideOffsetPx.value
                    alpha = dockAlpha.value
                    scaleX = dockScale.value
                    scaleY = dockScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            // Soft Concentric Neon-Pink Radial Absorption Ripples behind the capsule (unclipped)
            val tick = rippleFrameClock.value // subscribe Canvas to ripple progression
            Canvas(modifier = Modifier.matchParentSize()) {
                @Suppress("UNUSED_EXPRESSION")
                tick
                val now = android.os.SystemClock.uptimeMillis()
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val maxR = 58.dp.toPx()
                val minR = 18.dp.toPx()
                for (i in rippleSlots.indices) {
                    val started = rippleSlots[i]
                    if (started <= 0L) continue
                    val elapsed = (now - started).toFloat()
                    if (elapsed < 0f || elapsed > 500f) {
                        if (elapsed > 500f) rippleSlots[i] = -1L
                        continue
                    }
                    val u = FastOutSlowInEasing.transform((elapsed / 500f).coerceIn(0f, 1f))
                    val r = minR + (maxR - minR) * u
                    val ringAlpha = (1f - u).pow(1.4f) * 0.65f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF4D94).copy(alpha = ringAlpha * 0.52f),
                                Color(0xFFFF99C2).copy(alpha = ringAlpha * 0.24f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                }
            }

            // Sleek Frosted Liquid Glass Capsule (~72.dp x 42.dp, CornerRadius(21.dp))
            Surface(
                shape = RoundedCornerShape(HeartCollectorMath.DOCK_CORNER_RADIUS_DP.dp),
                color = Color(0xFF16161A).copy(alpha = 0.78f),
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFF4D94).copy(alpha = 0.85f),
                            Color(0xFFFF99C2).copy(alpha = 0.55f)
                        )
                    )
                ),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(min = HeartCollectorMath.DOCK_WIDTH_DP.dp)
                    .height(HeartCollectorMath.DOCK_HEIGHT_DP.dp)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached && !state.isTuckingOut) {
                            val topLeft = coords.positionInRoot()
                            val sz: IntSize = coords.size
                            state.dockCenterInRoot = Offset(
                                x = topLeft.x + sz.width * 0.5f,
                                y = topLeft.y + sz.height * 0.5f
                            )
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Glowing 3D Neon-Pink Heart Icon
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val c = Offset(size.width * 0.5f, size.height * 0.52f)
                        val r = size.minDimension * 0.44f
                        HeartBurstMath.buildHeartPath(heartIconPath, c.x, c.y, r * 1.22f)
                        drawPath(
                            path = heartIconPath,
                            color = Color(0xFFFF2E7E).copy(alpha = 0.34f),
                            style = Fill
                        )
                        HeartBurstMath.buildHeartPath(heartIconPath, c.x, c.y, r)
                        drawPath(
                            path = heartIconPath,
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFF99C2),
                                    Color(0xFFFF2E7E),
                                    Color(0xFFC20E58)
                                ),
                                center = Offset(c.x - r * 0.25f, c.y - r * 0.25f),
                                radius = r * 1.45f
                            ),
                            style = Fill
                        )
                        HeartBurstMath.buildHeartPath(
                            outPath = heartHighlightPath,
                            centerX = c.x - r * 0.22f,
                            centerY = c.y - r * 0.22f,
                            radiusPx = r * 0.34f
                        )
                        drawPath(
                            path = heartHighlightPath,
                            color = Color.White.copy(alpha = 0.5f),
                            style = Fill
                        )
                    }

                    // Dynamic Numeric Roll / Pop Counter (`❤️ 1` -> `+1`)
                    AnimatedContent(
                        targetState = displayedCount,
                        transitionSpec = {
                            (slideInVertically(tween(180)) { height -> height / 2 } + fadeIn(tween(150))) togetherWith
                                (slideOutVertically(tween(150)) { height -> -height / 2 } + fadeOut(tween(120)))
                        },
                        label = "collectorCountRoll"
                    ) { count ->
                        Text(
                            text = count.toString(),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
