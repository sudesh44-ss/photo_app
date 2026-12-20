package com.example.photo

import android.app.Application
import com.example.photo.engine.diagnostics.CrashReportManager
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.engine.performance.EphemeralExpiryWorker
import com.example.photo.engine.service.AppForegroundTracker

class GlimpseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReportManager.install(this)
        CrashReportManager.recordHistoricalExitReasons(this)
        AppForegroundTracker.attach()
        InstantMediaSyncEngine.attach(this)
        EphemeralExpiryWorker.schedulePeriodic(this)
    }
}
