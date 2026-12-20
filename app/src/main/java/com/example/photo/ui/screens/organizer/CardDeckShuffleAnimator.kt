package com.example.photo.ui.screens.organizer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay

/**
 * Pure physics constants and resting-deck math for the **Bottom-Up Shuffle & Deal Entrance**
 * (`101405.jpg`) on `SwipeOrganizerScreen` (`Quick Sort`).
 */
object CardDeckShuffleSpec {
    const val VISIBLE_DECK_DEPTH: Int = 4
    const val ENTRY_TRANSLATION_Y_DP: Float = 520f
    const val ENTRY_ALPHA: Float = 0.4f
    const val STAGGER_DELAY_MS: Long = 55L
    const val SPRING_DAMPING_RATIO: Float = 0.78f
    const val SPRING_STIFFNESS: Float = 380f

    private val ENTRY_TILTS_DEG = floatArrayOf(-4.5f, 3.5f, -2.0f, 2.5f)
    private val RESTING_TILTS_DEG = floatArrayOf(0f, -1.2f, 1.2f, -0.8f)
    private val RESTING_SCALES = floatArrayOf(1.0f, 0.96f, 0.92f, 0.89f)
    private val RESTING_OFFSET_Y_DP = floatArrayOf(0f, 14f, 28f, 40f)

    fun entryTiltForIndex(stackIndex: Int): Float =
        ENTRY_TILTS_DEG[stackIndex.coerceIn(0, ENTRY_TILTS_DEG.lastIndex)]

    fun restingTiltForIndex(stackIndex: Int): Float =
        RESTING_TILTS_DEG[stackIndex.coerceIn(0, RESTING_TILTS_DEG.lastIndex)]

    fun restingScaleForIndex(stackIndex: Int): Float =
        RESTING_SCALES[stackIndex.coerceIn(0, RESTING_SCALES.lastIndex)]

    fun restingOffsetYDpForIndex(stackIndex: Int): Float =
        RESTING_OFFSET_Y_DP[stackIndex.coerceIn(0, RESTING_OFFSET_Y_DP.lastIndex)]

    fun staggerDelayMsForIndex(stackIndex: Int): Long =
        stackIndex.coerceAtLeast(0).toLong() * STAGGER_DELAY_MS
}

data class CardDeckAnimatedTransform(
    val scale: Float,
    val translationYDp: Float,
    val rotationZDeg: Float,
    val alpha: Float
)

/**
 * Animates a card from below the viewport (`+520.dp`, `0.4f` alpha, staggered `55ms` shuffle tilt)
 * into its layered deck slot (`1.0f / 0.96f / 0.92f`, `0 / 14 / 28.dp`) using tuned spring physics,
 * and smoothly promotes underlying cards upward as the top card leaves or when Undo deals back.
 */
@Composable
fun rememberCardDeckTransform(
    itemId: Long,
    stackIndex: Int,
    dealEpoch: Int,
    isUndoRestore: Boolean,
    dragProgressFraction: Float
): CardDeckAnimatedTransform {
    val entryProgress = remember(itemId, dealEpoch) { Animatable(0f) }

    LaunchedEffect(itemId, dealEpoch) {
        entryProgress.snapTo(0f)
        if (!isUndoRestore && stackIndex > 0) {
            delay(CardDeckShuffleSpec.staggerDelayMsForIndex(stackIndex))
        }
        entryProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = CardDeckShuffleSpec.SPRING_DAMPING_RATIO,
                stiffness = CardDeckShuffleSpec.SPRING_STIFFNESS
            )
        )
    }

    val dragLift = dragProgressFraction.coerceIn(0f, 1f)
    val baseTargetScale = CardDeckShuffleSpec.restingScaleForIndex(stackIndex)
    val promotedScaleTarget = if (stackIndex == 0) {
        1.0f
    } else {
        val nextScale = CardDeckShuffleSpec.restingScaleForIndex(stackIndex - 1)
        lerp(baseTargetScale, nextScale, dragLift)
    }
    val baseTargetY = CardDeckShuffleSpec.restingOffsetYDpForIndex(stackIndex)
    val promotedYTarget = if (stackIndex == 0) {
        0f
    } else {
        val nextY = CardDeckShuffleSpec.restingOffsetYDpForIndex(stackIndex - 1)
        lerp(baseTargetY, nextY, dragLift)
    }

    val animatedSlotScale by animateFloatAsState(
        targetValue = promotedScaleTarget,
        animationSpec = spring(
            dampingRatio = CardDeckShuffleSpec.SPRING_DAMPING_RATIO,
            stiffness = CardDeckShuffleSpec.SPRING_STIFFNESS
        ),
        label = "deckSlotScale"
    )
    val animatedSlotOffsetY by animateFloatAsState(
        targetValue = promotedYTarget,
        animationSpec = spring(
            dampingRatio = CardDeckShuffleSpec.SPRING_DAMPING_RATIO,
            stiffness = CardDeckShuffleSpec.SPRING_STIFFNESS
        ),
        label = "deckSlotOffsetY"
    )
    val animatedRestingTilt by animateFloatAsState(
        targetValue = CardDeckShuffleSpec.restingTiltForIndex(stackIndex),
        animationSpec = spring(
            dampingRatio = CardDeckShuffleSpec.SPRING_DAMPING_RATIO,
            stiffness = CardDeckShuffleSpec.SPRING_STIFFNESS
        ),
        label = "deckSlotTilt"
    )

    val p = entryProgress.value.coerceIn(0f, 1.15f)
    val dealOffsetYDp = CardDeckShuffleSpec.ENTRY_TRANSLATION_Y_DP * (1f - p)
    val dealAlpha = (CardDeckShuffleSpec.ENTRY_ALPHA + (1f - CardDeckShuffleSpec.ENTRY_ALPHA) * p)
        .coerceIn(0f, 1f)
    val entryTilt = if (isUndoRestore) -3.5f else CardDeckShuffleSpec.entryTiltForIndex(stackIndex)
    val rotationDeg = lerp(entryTilt, animatedRestingTilt, p.coerceIn(0f, 1f))

    return CardDeckAnimatedTransform(
        scale = animatedSlotScale,
        translationYDp = animatedSlotOffsetY + dealOffsetYDp,
        rotationZDeg = rotationDeg,
        alpha = dealAlpha
    )
}
