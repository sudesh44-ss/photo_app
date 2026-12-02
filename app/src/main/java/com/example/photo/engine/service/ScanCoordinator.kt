package com.example.photo.engine.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.photo.data.AppPreferences
import com.example.photo.data.MediaRepository
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Authoritative coordinator synchronizing scan execution, lifecycle transitions,
 * persistence, background foreground service lifecycle, and UI observations.
 */
class ScanCoordinator private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var instance: ScanCoordinator? = null

        fun getInstance(context: Context): ScanCoordinator {
            return instance ?: synchronized(this) {
                instance ?: ScanCoordinator(context.applicationContext).also { instance = it }
            }
        }
    }

    private val repository = MediaRepository.getInstance(context)
    private val preferences = AppPreferences(context)
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeJob: Job? = null

    val scanProgress: StateFlow<ScanProgressInfo> = repository.scanProgress

    init {
        recoverInterruptedScanState()
    }

    val isScanActive: Boolean
        get() = repository.scanProgress.value.state.isActive || activeJob?.isActive == true

    /**
     * Entry point from UI: initiates foreground service which then requests execution.
     */
    fun startScan(includeNonScreenshots: Boolean, analysisDepth: String) {
        if (isScanActive) {
            if (repository.isPaused.value || repository.scanProgress.value.state.isPaused) {
                resumeScan()
            }
            return
        }

        val intent = Intent(context, ScanForegroundService::class.java).apply {
            action = ScanForegroundService.ACTION_START
            putExtra(ScanForegroundService.EXTRA_INCLUDE_NON_SCREENSHOTS, includeNonScreenshots)
            putExtra(ScanForegroundService.EXTRA_ANALYSIS_DEPTH, analysisDepth)
        }

        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            // In unit testing environment or restricted background startup fallback gracefully to direct execution
            android.util.Log.w("ScanCoordinator", "Could not start ForegroundService, executing in coordinator scope", e)
            executeScanPipeline(includeNonScreenshots, analysisDepth)
        }
    }

    /**
     * Executes the full library scan and intelligence analysis pipeline.
     */
    fun executeScanPipeline(includeNonScreenshots: Boolean, analysisDepth: String) {
        if (activeJob?.isActive == true) return

        ScanNotificationHelper.resetThrottle()
        activeJob = coordinatorScope.launch {
            try {
                // Step 1: Discover & Index
                repository.scanDeviceImages(
                    includeNonScreenshots = includeNonScreenshots,
                    onProgressUpdate = { progress ->
                        preferences.saveScanProgress(progress)
                    }
                )

                // Check cancellation
                val current = repository.scanProgress.value
                if (current.state == ScanState.CANCELLED || !isScanActive) {
                    return@launch
                }

                if (current.state == ScanState.COMPLETED || current.state == ScanState.NO_IMAGES_FOUND) {
                    repository.markInitialScanCompleted()
                }

                // Step 2: Deep AI Intelligence Analysis Pipeline
                repository.analyzePendingScreenshots(
                    analysisMode = analysisDepth,
                    onProgress = { _, _ ->
                        preferences.saveScanProgress(repository.scanProgress.value)
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                preferences.saveScanProgress(
                    repository.scanProgress.value.copy(
                        state = ScanState.CANCELLED,
                        statusMessage = "Scan cancelled"
                    )
                )
            } catch (e: Exception) {
                android.util.Log.e("ScanCoordinator", "Error during scan pipeline execution", e)
                preferences.saveScanProgress(
                    repository.scanProgress.value.copy(
                        state = ScanState.FAILED,
                        statusMessage = "Scan failed: ${e.localizedMessage}",
                        errorMessage = e.localizedMessage
                    )
                )
            } finally {
                persistCurrentState()
                activeJob = null
            }
        }
    }

    fun pauseScan() {
        repository.pauseScan()
        persistCurrentState()
    }

    fun resumeScan() {
        repository.resumeScan()
        if (activeJob == null || activeJob?.isActive != true) {
            executeScanPipeline(
                includeNonScreenshots = preferences.includeNonScreenshots.value,
                analysisDepth = preferences.analysisDepth.value
            )
        }
        persistCurrentState()
    }

    fun cancelScan() {
        repository.cancelScan()
        activeJob?.cancel()
        activeJob = null
        persistCurrentState()
    }

    fun persistCurrentState() {
        preferences.saveScanProgress(repository.scanProgress.value)
    }

    fun onAppTaskRemoved() {
        persistCurrentState()
    }

    private fun recoverInterruptedScanState() {
        coordinatorScope.launch {
            try {
                repository.queueDao.resetStaleProcessing(timeoutMs = 30_000L)
            } catch (_: Exception) {}
        }

        val lastProgress = preferences.loadLastScanProgress() ?: return
        // If the process was terminated while actively running, recover gracefully to PAUSED state
        if (lastProgress.state.isRunning) {
            val recovered = lastProgress.copy(
                state = ScanState.PAUSED,
                statusMessage = "Previous scan was interrupted. Tap Resume to continue."
            )
            repository.setScanProgress(recovered)
            repository.pauseScan()
        } else if (lastProgress.state.isPaused) {
            repository.setScanProgress(lastProgress)
            repository.pauseScan()
        }
    }
}
