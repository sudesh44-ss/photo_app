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

    @Volatile
    private var activeSegmentStartMs: Long = 0L

    @Volatile
    private var accumulatedElapsedMs: Long = 0L

    @Volatile
    private var userRequestedCancel: Boolean = false

    private fun currentSessionElapsedMs(): Long {
        val start = activeSegmentStartMs
        return if (start > 0L) {
            accumulatedElapsedMs + (System.currentTimeMillis() - start).coerceAtLeast(0L)
        } else {
            accumulatedElapsedMs
        }
    }

    val scanProgress: StateFlow<ScanProgressInfo> = repository.scanProgress

    init {
        recoverInterruptedScanState()
    }

    val isScanActive: Boolean
        get() = repository.scanProgress.value.state.isActive || activeJob?.isActive == true

    fun isPausedByUser(): Boolean = preferences.isScanPausedByUser()

    fun shouldAutoResumeSticky(): Boolean {
        val last = preferences.loadLastScanProgress() ?: return false
        return last.state.isRunning && !preferences.isScanPausedByUser()
    }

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

        // Clear any leftover pause/cancel state from an earlier session and reset the session timer
        userRequestedCancel = false
        preferences.setScanPausedByUser(false)
        repository.clearPauseForNewScan()
        accumulatedElapsedMs = 0L
        activeSegmentStartMs = System.currentTimeMillis()

        // Prime active state synchronously so ScanForegroundService never observes a stale terminal state
        repository.setScanProgress(
            ScanProgressInfo(
                state = ScanState.DISCOVERING,
                phase = ScanPhase.DISCOVERING_IMAGES,
                discoveryFraction = 0f,
                elapsedMillis = 0L,
                statusMessage = "Accessing device media store..."
            )
        )

        val effectiveIncludeNonScreenshots = true
        val intent = Intent(context, ScanForegroundService::class.java).apply {
            action = ScanForegroundService.ACTION_START
            putExtra(ScanForegroundService.EXTRA_INCLUDE_NON_SCREENSHOTS, effectiveIncludeNonScreenshots)
            putExtra(ScanForegroundService.EXTRA_ANALYSIS_DEPTH, analysisDepth)
        }

        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            // In unit testing environment or restricted background startup fallback gracefully to direct execution
            android.util.Log.w("ScanCoordinator", "Could not start ForegroundService, executing in coordinator scope", e)
            executeScanPipeline(effectiveIncludeNonScreenshots, analysisDepth)
        }
    }

    /**
     * Executes the full library scan and intelligence analysis pipeline.
     */
    fun executeScanPipeline(includeNonScreenshots: Boolean, analysisDepth: String) {
        if (activeJob?.isActive == true) return

        if (activeSegmentStartMs <= 0L) {
            accumulatedElapsedMs = repository.scanProgress.value.elapsedMillis.coerceAtLeast(0L)
            activeSegmentStartMs = System.currentTimeMillis()
        }
        ScanNotificationHelper.resetThrottle()
        activeJob = coordinatorScope.launch {
            try {
                // Step 1: Discover & Index (stay RUNNING if pending AI analysis follows)
                repository.scanDeviceImages(
                    includeNonScreenshots = includeNonScreenshots,
                    emitCompletionOnFinish = false,
                    elapsedMillisProvider = ::currentSessionElapsedMs,
                    onProgressUpdate = { progress ->
                        preferences.saveScanProgress(progress)
                    }
                )

                // Check cancellation or user-initiated pause before transitioning Discovery -> AI Phase 2
                val current = repository.scanProgress.value
                if (current.state == ScanState.CANCELLED ||
                    current.state == ScanState.FAILED ||
                    current.state == ScanState.NO_IMAGES_FOUND ||
                    current.state == ScanState.PERMISSION_MISSING ||
                    preferences.isScanPausedByUser() ||
                    repository.isPaused.value ||
                    !isScanActive
                ) {
                    return@launch
                }

                // Transition smoothly from Discovery (Green) into AI Analysis (Blue) without pausing
                val handoffTotal = maxOf(current.totalDiscovered, current.imagesProcessed + current.pendingAnalysis)
                val handoffProcessed = current.imagesProcessed.coerceIn(0, handoffTotal)
                val handoffPending = (handoffTotal - handoffProcessed).coerceAtLeast(0)
                val runningHandoff = current.copy(
                    state = ScanState.RUNNING,
                    phase = com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS,
                    totalDiscovered = handoffTotal,
                    imagesProcessed = handoffProcessed,
                    pendingAnalysis = handoffPending,
                    discoveryFraction = null,
                    elapsedMillis = currentSessionElapsedMs(),
                    statusMessage = "Starting AI analysis..."
                )
                repository.setScanProgress(runningHandoff)
                preferences.saveScanProgress(runningHandoff)

                // Step 2: Deep AI Intelligence Analysis Pipeline (Pass 1/2: Smart Categories, CLIP & OCR)
                repository.analyzePendingScreenshots(
                    analysisMode = analysisDepth,
                    elapsedMillisProvider = ::currentSessionElapsedMs,
                    emitCompletionOnFinish = false,
                    onProgress = { _, _ ->
                        preferences.saveScanProgress(repository.scanProgress.value)
                    }
                )

                // Step 3: Immediately emit COMPLETED once Screenshots, Non-Screenshots & Categories are indexed (0 Pending)
                val stage1TotalDiscovered = repository.scanProgress.value.totalDiscovered
                val afterAnalysis = repository.scanProgress.value
                val shouldComplete = afterAnalysis.state == ScanState.RUNNING ||
                    afterAnalysis.state == ScanState.DISCOVERING ||
                    afterAnalysis.state == ScanState.RESUMING
                if (shouldComplete && !preferences.isScanPausedByUser() && !repository.isPaused.value) {
                    preferences.setScanPausedByUser(false)
                    val total = maxOf(stage1TotalDiscovered, afterAnalysis.totalDiscovered, afterAnalysis.imagesProcessed)
                    val activeSnapshot = repository.items.value
                    val scTotal = if (activeSnapshot.isNotEmpty()) activeSnapshot.count { it.isScreenshot } else afterAnalysis.screenshotsCount
                    val nonScTotal = if (activeSnapshot.isNotEmpty()) (activeSnapshot.size - scTotal).coerceAtLeast(0) else afterAnalysis.nonScreenshotsCount
                    val frozenElapsed = currentSessionElapsedMs()
                    activeSegmentStartMs = 0L
                    accumulatedElapsedMs = frozenElapsed
                    val completedInfo = afterAnalysis.copy(
                        state = ScanState.COMPLETED,
                        phase = ScanPhase.IDLE,
                        totalDiscovered = total,
                        imagesProcessed = total,
                        pendingAnalysis = 0,
                        screenshotsCount = scTotal,
                        nonScreenshotsCount = nonScTotal,
                        pendingHashCount = 0,
                        pendingOcrCount = 0,
                        pendingCategoryCount = 0,
                        discoveryFraction = null,
                        elapsedMillis = frozenElapsed,
                        currentFileName = null,
                        currentFolderLabel = null,
                        scanningSpeedImgPerSec = 0,
                        timeRemainingSeconds = 0,
                        statusMessage = "All screenshots & non-screenshots are indexed and ready",
                        lastCompletedTimestampMs = System.currentTimeMillis()
                    )
                    repository.setScanProgress(completedInfo)
                    preferences.saveScanProgress(completedInfo)
                    // Run incremental face clustering silently in background without keeping Scan UI stuck at 100%
                    coordinatorScope.launch {
                        repository.runDeepFacePassForPipeline(
                            elapsedMillisProvider = { frozenElapsed },
                            updateScanProgress = false
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (userRequestedCancel) {
                    val idleInfo = repository.scanProgress.value.copy(
                        state = ScanState.INITIAL,
                        elapsedMillis = currentSessionElapsedMs(),
                        statusMessage = "Ready to scan device • 100% On-device & private",
                        errorMessage = null
                    )
                    repository.setScanProgress(idleInfo)
                    preferences.saveScanProgress(idleInfo)
                } else {
                    // OS/service cancellation: preserve checkpoint progress & RUNNING state so resume picks up here.
                    val checkpoint = repository.scanProgress.value.copy(
                        elapsedMillis = currentSessionElapsedMs()
                    )
                    preferences.saveScanProgress(checkpoint)
                }
                throw e
            } catch (e: Exception) {
                android.util.Log.e("ScanCoordinator", "Error during scan pipeline execution", e)
                preferences.saveScanProgress(
                    repository.scanProgress.value.copy(
                        state = ScanState.FAILED,
                        elapsedMillis = currentSessionElapsedMs(),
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
        preferences.setScanPausedByUser(true)
        val frozenElapsed = currentSessionElapsedMs()
        accumulatedElapsedMs = frozenElapsed
        activeSegmentStartMs = 0L
        repository.pauseScan(elapsedMillis = frozenElapsed)
        persistCurrentState()
    }

    fun resumeScan() {
        userRequestedCancel = false
        preferences.setScanPausedByUser(false)
        val savedElapsed = maxOf(accumulatedElapsedMs, repository.scanProgress.value.elapsedMillis).coerceAtLeast(0L)
        accumulatedElapsedMs = savedElapsed
        activeSegmentStartMs = System.currentTimeMillis()
        repository.resumeScan(elapsedMillis = savedElapsed)
        if (activeJob == null || activeJob?.isActive != true) {
            executeScanPipeline(
                includeNonScreenshots = true,
                analysisDepth = preferences.analysisDepth.value
            )
        }
        persistCurrentState()
    }

    fun cancelScan() {
        userRequestedCancel = true
        preferences.setScanPausedByUser(false)
        accumulatedElapsedMs = 0L
        activeSegmentStartMs = 0L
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
        accumulatedElapsedMs = lastProgress.elapsedMillis.coerceAtLeast(0L)
        activeSegmentStartMs = 0L
        // If OS restarted process while RUNNING (and NOT explicitly paused by user), auto-resume from checkpoint
        if (lastProgress.state.isRunning && !preferences.isScanPausedByUser()) {
            repository.setScanProgress(
                lastProgress.copy(statusMessage = "Auto-resuming scan from checkpoint...")
            )
            val resumeIntent = Intent(context, ScanForegroundService::class.java).apply {
                action = ScanForegroundService.ACTION_RESUME
            }
            try {
                ContextCompat.startForegroundService(context, resumeIntent)
            } catch (_: Exception) {
                resumeScan()
            }
        } else if (lastProgress.state.isPaused || (lastProgress.state.isRunning && preferences.isScanPausedByUser())) {
            val pausedProgress = lastProgress.copy(state = ScanState.PAUSED)
            repository.setScanProgress(pausedProgress)
            repository.pauseScan(elapsedMillis = pausedProgress.elapsedMillis)
        }
    }
}
