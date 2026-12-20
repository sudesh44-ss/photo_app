package com.example.photo.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import java.util.concurrent.ConcurrentHashMap

/**
 * Non-recomposition-triggering screen-coordinate registry storing `coords.boundsInRoot()`
 * for active grid thumbnails so [SwipeToDismissMediaContainer] can animate dismissed photos
 * directly back into their exact grid slot.
 */
class ThumbnailBoundsRegistry {
    private val boundsMap = ConcurrentHashMap<String, Rect>()

    fun updateBounds(key: String, bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) {
            boundsMap[key] = bounds
        }
    }

    fun updateMediaBounds(mediaId: Long, bounds: Rect) {
        updateBounds(localMediaKey(mediaId), bounds)
    }

    fun updateCloudMediaBounds(cloudMediaId: Long, bounds: Rect) {
        updateBounds(cloudMediaKey(cloudMediaId), bounds)
    }

    fun removeBounds(key: String) {
        boundsMap.remove(key)
    }

    fun removeMediaBounds(mediaId: Long) {
        removeBounds(localMediaKey(mediaId))
    }

    fun removeCloudMediaBounds(cloudMediaId: Long) {
        removeBounds(cloudMediaKey(cloudMediaId))
    }

    fun getBounds(key: String): Rect? = boundsMap[key]

    fun getMediaBounds(mediaId: Long): Rect? = getBounds(localMediaKey(mediaId))

    fun getCloudMediaBounds(cloudMediaId: Long): Rect? = getBounds(cloudMediaKey(cloudMediaId))

    fun clear() {
        boundsMap.clear()
    }

    companion object {
        fun localMediaKey(mediaId: Long): String = "media:$mediaId"
        fun cloudMediaKey(cloudMediaId: Long): String = "cloud:$cloudMediaId"
    }
}

val LocalThumbnailBoundsRegistry = staticCompositionLocalOf<ThumbnailBoundsRegistry?> { null }
