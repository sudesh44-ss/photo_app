package com.example.photo.model

/**
 * Scan lifecycle states for local image scanning and AI intelligence processing.
 */
enum class ScanState {
    INITIAL,            // Ready to scan / initial state
    IDLE,               // Idle state
    DISCOVERING,        // Discovering device media files
    RUNNING,            // Active scanning / processing
    PAUSING,            // Transitioning to paused
    PAUSED,             // Paused by user or battery/thermal constraints
    RESUMING,           // Resuming from paused state
    CANCELLING,         // Transitioning to cancelled
    CANCELLED,          // Scan cancelled by user
    COMPLETED,          // Completed all scanning and intelligence analysis
    FAILED,             // Failed with error
    NO_IMAGES_FOUND,    // MediaStore scan returned 0 images
    PERMISSION_MISSING; // Required storage or media permission missing

    val isActive: Boolean
        get() = this in setOf(DISCOVERING, RUNNING, PAUSING, PAUSED, RESUMING, CANCELLING)

    val isRunning: Boolean
        get() = this in setOf(DISCOVERING, RUNNING, RESUMING)

    val isPaused: Boolean
        get() = this in setOf(PAUSED, PAUSING)
}

/**
 * Granular phases of the scanning and intelligence pipeline.
 */
enum class ScanPhase(val displayName: String) {
    IDLE("Idle"),
    DISCOVERING_IMAGES("Discovering Images"),
    INDEXING("Indexing"),
    OCR_PROCESSING("OCR Processing"),
    AI_IMAGE_ANALYSIS("AI Image Analysis"),
    CLASSIFICATION("Classification"),
    CATEGORY_DISCOVERY("Category Discovery"),
    SEARCH_INDEXING("Search Indexing"),
    FINALIZING("Finalizing")
}

/**
 * Real-time scan progress details synchronized across UI, Worker, Service, and Notification.
 */
data class ScanProgressInfo(
    val state: ScanState = ScanState.INITIAL,
    val phase: ScanPhase = ScanPhase.IDLE,
    val totalDiscovered: Int = 0,
    val imagesProcessed: Int = 0,
    val pendingAnalysis: Int = 0,
    val duplicateImages: Int = 0,
    val failedImages: Int = 0,
    val currentFileName: String? = null,
    val statusMessage: String = "Ready to scan",
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (totalDiscovered > 0) {
            (imagesProcessed.toFloat() / totalDiscovered.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val progressPercent: Int
        get() = (progressFraction * 100).toInt()
}
