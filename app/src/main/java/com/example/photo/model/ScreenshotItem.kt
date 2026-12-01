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
    val isRecycled: Boolean = false,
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
    val cachedSourceSize: Long = 0L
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
            if (!isRecycled || recycledAt == null) return 30
            val elapsedDays = ((System.currentTimeMillis() - recycledAt) / (1000 * 60 * 60 * 24)).toInt()
            return (30 - elapsedDays).coerceAtLeast(0)
        }
}
