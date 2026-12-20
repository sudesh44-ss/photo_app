package com.example.photo.engine.editor

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Pure angle normalization, cardinal 90-degree magnetic snap, and editor decomposition math
 * shared between Full-Screen Viewer (`ViewerScreen`) and Pro Image Editor (`ImageEditorScreen`).
 */
object RotationGestureMath {

    const val CARDINAL_SNAP_THRESHOLD_DEG = 4f
    const val ROTATION_EPSILON_DEG = 0.25f

    data class SnapResult(
        val angleDeg: Float,
        val snappedCardinalDeg: Float?,
        val didSnap: Boolean
    )

    fun normalizeDegrees360(degrees: Float): Float {
        val mod = ((degrees % 360f) + 360f) % 360f
        return if (mod >= 359.999f || mod <= 0.001f) 0f else mod
    }

    fun isRotated(degrees: Float): Boolean {
        val norm = normalizeDegrees360(degrees)
        return norm > ROTATION_EPSILON_DEG && norm < (360f - ROTATION_EPSILON_DEG)
    }

    fun nearestWholeDegrees(degrees: Float): Int {
        val rounded = normalizeDegrees360(degrees).roundToInt() % 360
        return rounded
    }

    fun shortestSignedDelta(targetDeg: Float, baseDeg: Float): Float {
        var diff = (targetDeg - baseDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff <= -180f) diff += 360f
        return diff
    }

    /**
     * Snaps smoothly to 0°, 90°, 180°, or 270° when within ±[thresholdDeg].
     */
    fun snapCardinalAngle(
        rawDegrees: Float,
        thresholdDeg: Float = CARDINAL_SNAP_THRESHOLD_DEG
    ): SnapResult {
        val norm = normalizeDegrees360(rawDegrees)
        val cardinals = floatArrayOf(0f, 90f, 180f, 270f, 360f)
        var bestCardinal = 0f
        var bestAbsDiff = Float.MAX_VALUE
        for (c in cardinals) {
            val diff = abs(norm - c)
            if (diff < bestAbsDiff) {
                bestAbsDiff = diff
                bestCardinal = c
            }
        }
        return if (bestAbsDiff <= thresholdDeg) {
            val snapped = bestCardinal % 360f
            SnapResult(angleDeg = snapped, snappedCardinalDeg = snapped, didSnap = true)
        } else {
            SnapResult(angleDeg = norm, snappedCardinalDeg = null, didSnap = false)
        }
    }

    /**
     * Decomposes any continuous rotation angle (0..360°) into (`rotationQuarterTurns`, `straightenDeg`)
     * matching `EditorState.rotationQuarterTurns` (0..3) and `EditorState.straightenDeg` (-45..45°).
     */
    fun decomposeRotationDegrees(totalDegrees: Float): Pair<Int, Float> {
        val norm = normalizeDegrees360(totalDegrees)
        val qTurns = ((floor((norm + 45f) / 90f).toInt() % 4) + 4) % 4
        val fine = shortestSignedDelta(norm, qTurns * 90f).coerceIn(-45f, 45f)
        return qTurns to fine
    }

    fun formatEditorAngleBadge(totalDegrees: Float): String {
        val norm = normalizeDegrees360(totalDegrees)
        val display = if (norm > 180f) norm - 360f else norm
        val clean = if (abs(display) < 0.05f) 0f else display
        return String.format(Locale.US, "%.1f°", clean)
    }
}
