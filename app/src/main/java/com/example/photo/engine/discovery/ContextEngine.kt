package com.example.photo.engine.discovery

import kotlin.math.abs

/**
 * Information regarding adjacent screenshot context and workflow burst detection.
 */
data class ScreenshotContextInfo(
    val imageId: Long,
    val isPartOfBurst: Boolean,
    val relatedNearbyImageIds: List<Long>,
    val workflowSessionHint: String?
)

/**
 * Context Engine that inspects temporal proximity, timestamp burst sequences,
 * and semantic continuity across screenshots.
 */
class ContextEngine(
    private val maxBurstGapMs: Long = 15 * 60 * 1000L // 15 minutes window
) {

    /**
     * Identifies screenshots captured within the burst window of the target screenshot.
     */
    fun findTemporalContext(
        targetImageId: Long,
        targetTimestamp: Long,
        allImagesTimestamps: List<Pair<Long, Long>> // List of (imageId, timestampMs)
    ): ScreenshotContextInfo {
        if (targetTimestamp <= 0L) {
            return ScreenshotContextInfo(targetImageId, false, emptyList(), null)
        }

        val nearbyIds = mutableListOf<Long>()
        for ((otherId, otherTime) in allImagesTimestamps) {
            if (otherId == targetImageId) continue
            if (abs(otherTime - targetTimestamp) <= maxBurstGapMs) {
                nearbyIds.add(otherId)
            }
        }

        val isBurst = nearbyIds.size >= 2
        val sessionHint = when {
            isBurst && nearbyIds.size >= 4 -> "Rapid Capture Sequence (${nearbyIds.size + 1} screenshots)"
            isBurst -> "Workflow Session"
            else -> null
        }

        return ScreenshotContextInfo(
            imageId = targetImageId,
            isPartOfBurst = isBurst,
            relatedNearbyImageIds = nearbyIds,
            workflowSessionHint = sessionHint
        )
    }
}
