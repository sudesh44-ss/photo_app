package com.example.photo.model

import android.net.Uri

/**
 * Represents an indexed image or screenshot from the user's device library.
 */
data class ScreenshotItem(
    val id: Long,
    val uri: Uri,
    val filePath: String,
    val filename: String,
    val dateAdded: Long,
    val dateModified: Long,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val isScreenshot: Boolean = true,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val isArchived: Boolean = false,
    val isRecycled: Boolean = false,
    val isDuplicate: Boolean = false,
    val isFailed: Boolean = false,
    val sharpnessScore: Float? = null,
    val isBlurry: Boolean = false,
    val recycledAt: Long? = null,
    val categoryId: String? = null,
    val additionalCategoryIds: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val collectionIds: List<String> = emptyList(),
    // Intelligence attributes (only populated when actual analysis exists)
    val aiTitle: String? = null,
    val aiDescription: String? = null,
    val topic: String? = null,
    val subtopic: String? = null,
    val contentType: String? = null,
    val purpose: String? = null,
    val sourcePlatform: String? = null,
    val relatedConcepts: List<String> = emptyList(),
    val ocrText: String? = null,
    val confidence: Float? = null,
    val confidenceLevel: String? = null,
    val uncertaintyReasons: List<String> = emptyList(),
    val explanation: String? = null,
    val categoryProvenance: String? = null,
    val ocrQuality: Float? = null,
    val analysisVersion: String? = null,
    val analysisTimestamp: Long? = null,
    val relatedImageIds: List<Long> = emptyList(),
    val sha256Hash: String? = null,
    val dhash: String? = null,
    val phash: String? = null,
    val vaultFilePath: String? = null,
    val originalRelativePath: String? = null,
    val originalDisplayName: String? = null,
    val originalMimeType: String? = null,
    val originalDateTaken: Long? = null,
    val hiddenByFolderId: String? = null,
    val thumbnailPath: String? = null,
    val cachedSourceModified: Long = 0L,
    val cachedSourceSize: Long = 0L,
    val locationName: String? = null,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
    val bucketId: String? = null,
    val bucketName: String? = null,
    val similarGroupId: Long? = null,
    val isSelfie: Boolean = false,
    val hasCameraExif: Boolean = false,
    val ephemeralCategory: String? = null,
    val autoExpireEnabled: Boolean = false,
    val expiresAtTimestampMs: Long? = null,
    val isEmergencyIce: Boolean = false,
    val authenticitySealStatus: String? = null,
    val authenticitySealSignature: String? = null,
    val authenticitySealedSha256: String? = null,
    val authenticitySealedAtMs: Long? = null
) {
    val resolutionString: String
        get() = if (width > 0 && height > 0) "${width} × ${height}" else "Unknown"

    val formattedSize: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> String.format("%.1f MB", sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024 -> String.format("%.1f KB", sizeBytes / 1024.0)
            else -> "$sizeBytes B"
        }

    val daysRemainingInRecycleBin: Int
        get() {
            if (!isRecycled) return 30
            return com.example.photo.engine.storage.SystemTrashRepository.computeDaysRemaining(
                expiresAtMs = expiresAtTimestampMs,
                recycledAtMs = recycledAt
            )
        }
}
