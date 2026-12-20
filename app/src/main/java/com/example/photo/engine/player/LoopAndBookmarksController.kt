package com.example.photo.engine.player

import com.example.photo.engine.db.dao.VideoBookmarkEntity

data class AbLoopRange(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs + 250L

    fun withPointA(ms: Long): AbLoopRange {
        val clamped = ms.coerceAtLeast(0L)
        val b = pointBMs
        return if (b != null && b <= clamped + 250L) {
            copy(pointAMs = clamped, pointBMs = null)
        } else {
            copy(pointAMs = clamped)
        }
    }

    fun withPointB(ms: Long): AbLoopRange {
        val clamped = ms.coerceAtLeast(0L)
        val a = pointAMs
        return if (a != null && clamped < a) {
            AbLoopRange(pointAMs = clamped, pointBMs = a)
        } else {
            copy(pointBMs = clamped)
        }
    }
}

/**
 * Controller math for Video Player A-B Loop markers & clickable seekbar Bookmark Pins.
 */
object LoopAndBookmarksController {

    const val MIN_LOOP_SPAN_MS: Long = 300L

    fun shouldLoopBackToA(positionMs: Long, range: AbLoopRange): Boolean {
        if (!range.isActive) return false
        val endB = range.pointBMs ?: return false
        return positionMs >= endB
    }

    fun computeMarkerFraction(timestampMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun findNearestBookmark(
        fraction: Float,
        durationMs: Long,
        bookmarks: List<VideoBookmarkEntity>,
        toleranceFraction: Float = 0.03f
    ): VideoBookmarkEntity? {
        if (durationMs <= 0L || bookmarks.isEmpty()) return null
        return bookmarks.minByOrNull { bm ->
            kotlin.math.abs(computeMarkerFraction(bm.timestampMs, durationMs) - fraction)
        }?.takeIf { bm ->
            kotlin.math.abs(computeMarkerFraction(bm.timestampMs, durationMs) - fraction) <= toleranceFraction
        }
    }
}
