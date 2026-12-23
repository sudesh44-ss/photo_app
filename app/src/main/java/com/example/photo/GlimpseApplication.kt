package com.example.photo

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import com.example.photo.engine.ai.FaceEmbeddingExtractor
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
        // NOTE: TRIM_MEMORY_RUNNING_LOW (10) and TRIM_MEMORY_RUNNING_CRITICAL (15)
        // are numerically LESS than TRIM_MEMORY_UI_HIDDEN (20). Previously checking
        // only `>= TRIM_MEMORY_UI_HIDDEN` missed foreground OOM pressure completely.
        val isForegroundPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val isBackgroundOrHidden = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        if (isForegroundPressure || isBackgroundOrHidden) {
            clearImageMemoryCaches()
            releaseMlTempBuffers()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        clearImageMemoryCaches()
        releaseMlTempBuffers()
    }

    private fun clearImageMemoryCaches() {
        runCatching { AppImageLoader.get(this).memoryCache?.clear() }
        runCatching { CloudImageLoader.get(this).memoryCache?.clear() }
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }

    private fun releaseMlTempBuffers() {
        runCatching { FaceEmbeddingExtractor.getInstance(this).releaseTempBuffers() }
    }
}
