package com.example.photo.util

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

/**
 * Singleton Coil ImageLoader configured for ultra-fast 120fps Jetpack Compose grid scrolling:
 * - Memory Cache: 25% of available app RAM.
 * - Disk Cache: 250 MB for downloaded and processed images.
 * - Crossfade disabled by default to eliminate grid thumbnail pop-in/lag.
 */
object AppImageLoader {

    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildImageLoader(context.applicationContext).also {
                instance = it
                // Set as Coil's default singleton
                coil.Coil.setImageLoader(it)
            }
        }
    }

    private fun buildImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "coil_image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024) // 250 MB
                    .build()
            }
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}
