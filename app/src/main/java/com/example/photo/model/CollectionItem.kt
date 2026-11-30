package com.example.photo.model

/**
 * Represents a manual or automatic collection of screenshots.
 */
data class CollectionItem(
    val id: String,
    val name: String,
    val description: String = "",
    val coverScreenshotId: Long? = null,
    val isAuto: Boolean = false,
    val isFavoriteCollection: Boolean = false,
    val isSavedCollection: Boolean = false,
    val isTaggedCollection: Boolean = false,
    val isHidden: Boolean = false,
    val imageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isUserCreated: Boolean = !isAuto && !isFavoriteCollection && !isSavedCollection && !isTaggedCollection,
    val isNew: Boolean = isUserCreated && (System.currentTimeMillis() - createdAt < 24 * 60 * 60 * 1000L || imageCount == 0)
)
