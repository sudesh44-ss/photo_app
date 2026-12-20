package com.example.photo.engine.vault

import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.model.ScreenshotItem

/**
 * Coordinates Video Vault persistence, entity conversion for `MediaStore.Video` items,
 * and instant public visibility isolation across gallery feeds and video folders.
 */
object VideoHideRepository {

    fun toHiddenVideoImageEntity(
        video: VideoMediaItem,
        mimeType: String = "video/mp4"
    ): ImageEntity {
        val now = System.currentTimeMillis()
        val addedMs = if (video.dateAdded > 0L) video.dateAdded else now
        return ImageEntity(
            id = video.id,
            uriString = (video.uri as Any?)?.toString().orEmpty(),
            filePath = video.filePath,
            filename = video.filename,
            mimeType = mimeType,
            sizeBytes = video.sizeBytes,
            width = video.width,
            height = video.height,
            dateAdded = addedMs,
            dateModified = addedMs,
            isScreenshot = false,
            isFavorite = false,
            isHidden = false,
            isArchived = false,
            isRecycled = false,
            status = "ANALYZED",
            originalRelativePath = video.relativePath,
            originalDisplayName = video.filename,
            originalMimeType = mimeType,
            originalDateTaken = addedMs,
            isVideo = true,
            durationMs = video.durationMs,
            bucketId = video.bucketId,
            bucketName = video.bucketName
        )
    }

    fun filterVisibleVideos(
        videos: List<VideoMediaItem>,
        hiddenItems: List<ScreenshotItem>,
        pendingHiddenIds: Set<Long> = emptySet()
    ): List<VideoMediaItem> {
        if (videos.isEmpty()) return emptyList()
        val hiddenIds = HashSet<Long>(hiddenItems.size + pendingHiddenIds.size).apply {
            pendingHiddenIds.forEach { add(it) }
            hiddenItems.forEach { if (it.isVideo || it.isHidden) add(it.id) }
        }
        val hiddenPaths = HashSet<String>().apply {
            hiddenItems.forEach { if (it.filePath.isNotBlank()) add(it.filePath) }
        }
        if (hiddenIds.isEmpty() && hiddenPaths.isEmpty()) return videos
        return videos.filter { v ->
            v.id !in hiddenIds && (v.filePath.isBlank() || v.filePath !in hiddenPaths)
        }
    }

    fun formatHiddenCountLabel(
        count: Int,
        singular: String,
        plural: String
    ): String = "$count ${if (count == 1) singular else plural}"

    fun formatHideUndoMessage(
        hiddenCount: Int,
        videosOnly: Boolean = true
    ): String = when {
        hiddenCount <= 1 && videosOnly -> "Video moved to Hidden Videos"
        videosOnly -> "$hiddenCount videos moved to Hidden Videos"
        hiddenCount <= 1 -> "Moved to Hidden Vault"
        else -> "$hiddenCount items moved to Hidden Vault"
    }
}
