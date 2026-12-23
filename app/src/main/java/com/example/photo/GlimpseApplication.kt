package com.example.photo

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import com.example.photo.engine.cloud.CloudImageLoader
import com.example.photo.engine.diagnostics.CrashReportManager
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.engine.performance.EphemeralExpiryWorker
import com.example.photo.engine.service.AppForegroundTracker
import com.example.photo.util.AppImageLoader

class GlimpseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReportManager.install(this)
        CrashReportManager.recordHistoricalExitReasons(this)
        AppForegroundTracker.attach()
        InstantMediaSyncEngine.attach(this)
        EphemeralExpiryWorker.schedulePeriodic(this)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            clearImageMemoryCaches()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        clearImageMemoryCaches()
    }

    private fun clearImageMemoryCaches() {
        runCatching { AppImageLoader.get(this).memoryCache?.clear() }
        runCatching { CloudImageLoader.get(this).memoryCache?.clear() }
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
