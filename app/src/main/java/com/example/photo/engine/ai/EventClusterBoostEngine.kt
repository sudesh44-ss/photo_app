package com.example.photo.engine.ai

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class EventVisualSignals(
    val realHumanFaceCount: Int = 0,
    val avgSmilingProbability: Float = 0f,
    val isEveningOrNight: Boolean = false,
    val warmColorfulScore: Float = 0f,
    val capturedTimestampMs: Long = 0L
)

data class TemporalEventItem(
    val imageId: Long,
    val timestampMs: Long,
    val baseEventScore: Float,
    val eventLabel: String? = null
)

/**
 * Abstract Event & Scene Boosting Engine (100% On-Device).
 *
 * 1. Computes multi-face smiling (`>= 2` real humans with avg smile `>= 0.60f`) &
 *    evening/warm lighting (`18:00..02:30` vibrant warm histogram) event synergy boosts.
 * 2. Propagates contextual event membership across a 120-minute (2-hour) temporal
 *    sliding window when `>= 4` photos achieve high event confidence (`>= 0.72f`).
 */
object EventClusterBoostEngine {

    const val DEFAULT_TEMPORAL_WINDOW_MS = 120L * 60L * 1000L // 2 hours
    const val MIN_EVENT_ANCHORS_IN_WINDOW = 4
    const val MIN_HIGH_CONFIDENCE_EVENT_SCORE = 0.72f
    const val TEMPORAL_WINDOW_CONTEXT_BOOST = 0.18f

    const val MIN_SMILING_PROBABILITY = 0.60f
    const val MIN_WARM_COLORFUL_SCORE = 0.55f

    /**
     * Checks whether local capture hour falls in evening/night celebration hours (`18:00..02:30`).
     */
    fun isEveningOrNightCapture(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (timestampMs <= 0L) return false
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return hour >= 18 || hour < 2 || (hour == 2 && minute <= 30)
    }

    /**
     * Evaluates evening/party warm lighting & colorfulness from sampled RGB pixels.
     * Returns `Pair(isDarkOrEveningLighting, warmColorfulScore in 0f..1f)`.
     */
    fun analyzeEveningWarmHistogram(pixels: IntArray, width: Int, height: Int): Pair<Boolean, Float> {
        if (width < 4 || height < 4 || pixels.isEmpty()) return false to 0f
        val step = maxOf(1, (width * height) / 1024)
        var sampled = 0
        var darkOrWarmNightCount = 0
        var colorfulCount = 0
        var warmToneCount = 0

        var idx = 0
        while (idx < pixels.size) {
            val px = pixels[idx]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val luma = (299 * r + 587 * g + 114 * b) / 1000f
            val sat = if (maxC > 0) (maxC - minC).toFloat() / maxC.toFloat() else 0f

            if (luma < 125f || (r >= b + 18 && sat >= 0.28f)) {
                darkOrWarmNightCount++
            }
            if (sat >= 0.36f && luma >= 42f) {
                colorfulCount++
            }
            if (r >= b + 16 && r >= 70) {
                warmToneCount++
            }
            sampled++
            idx += step
        }
        if (sampled == 0) return false to 0f
        val darkRatio = darkOrWarmNightCount.toFloat() / sampled.toFloat()
        val colorfulRatio = colorfulCount.toFloat() / sampled.toFloat()
        val warmRatio = warmToneCount.toFloat() / sampled.toFloat()

        val isEveningLook = darkRatio >= 0.45f
        val warmColorful = ((colorfulRatio * 0.55f) + (warmRatio * 0.45f) * 1.4f).coerceIn(0f, 1f)
        return isEveningLook to warmColorful
    }

    /**
     * Multi-Face Smiling + Night Lighting Synergy Boost:
     * - `>= 2` real faces + avg smiling >= `0.60f`: `+0.14f` base boost.
     * - With evening/night timestamp or dark look + warm colorfulness >= `0.55f`: `+0.22f` total boost.
     * - Evening party lighting alone without faces or 1 smiling face: gentle `+0.06f`..`+0.09f`.
     */
    fun computeImageEventBoost(signals: EventVisualSignals): Float {
        val multiFaceSmiling = signals.realHumanFaceCount >= 2 &&
            signals.avgSmilingProbability >= MIN_SMILING_PROBABILITY
        val eveningTimestamp = signals.isEveningOrNight ||
            isEveningOrNightCapture(signals.capturedTimestampMs)
        val warmColorful = signals.warmColorfulScore >= MIN_WARM_COLORFUL_SCORE

        return when {
            multiFaceSmiling && eveningTimestamp && warmColorful -> 0.22f
            multiFaceSmiling && (eveningTimestamp || warmColorful) -> 0.18f
            multiFaceSmiling -> 0.14f
            signals.realHumanFaceCount >= 1 && signals.avgSmilingProbability >= MIN_SMILING_PROBABILITY &&
                eveningTimestamp && warmColorful -> 0.11f
            eveningTimestamp && warmColorful -> 0.06f
            else -> 0f
        }
    }

    /**
     * 120-Minute Temporal Window Event Propagation:
     * When any contiguous 120-minute window contains at least [minAnchorCount] (`4`) photos
     * scoring >= [minAnchorScore] (`0.72f`), every remaining photo in that window receives
     * a +[boostAmount] (`+0.18f`) contextual event boost (so detail shots / cakes / blurry dance
     * frames from the same event also match event searches like "Party" or "Wedding").
     */
    fun propagateTemporalEventBoost(
        items: List<TemporalEventItem>,
        windowMs: Long = DEFAULT_TEMPORAL_WINDOW_MS,
        minAnchorCount: Int = MIN_EVENT_ANCHORS_IN_WINDOW,
        minAnchorScore: Float = MIN_HIGH_CONFIDENCE_EVENT_SCORE,
        boostAmount: Float = TEMPORAL_WINDOW_CONTEXT_BOOST
    ): Map<Long, Float> {
        if (items.isEmpty()) return emptyMap()
        val sorted = items.filter { it.timestampMs > 0L }.sortedBy { it.timestampMs }
        if (sorted.isEmpty()) return items.associate { it.imageId to it.baseEventScore.coerceIn(0f, 1f) }

        val boostedIds = HashSet<Long>()
        var left = 0
        var anchorCountInWindow = 0

        for (right in sorted.indices) {
            if (sorted[right].baseEventScore >= minAnchorScore) {
                anchorCountInWindow++
            }
            while (sorted[right].timestampMs - sorted[left].timestampMs > windowMs) {
                if (sorted[left].baseEventScore >= minAnchorScore) {
                    anchorCountInWindow--
                }
                left++
            }
            if (anchorCountInWindow >= minAnchorCount) {
                for (k in left..right) {
                    boostedIds.add(sorted[k].imageId)
                }
            }
        }

        val result = LinkedHashMap<Long, Float>(items.size)
        for (item in items) {
            val base = item.baseEventScore.coerceIn(0f, 1f)
            val finalScore = if (item.imageId in boostedIds && base < minAnchorScore) {
                (base + boostAmount).coerceIn(0f, 1f)
            } else {
                base
            }
            result[item.imageId] = finalScore
        }
        return result
    }
}
