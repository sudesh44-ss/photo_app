package com.example.photo.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
    SCANNING_SCREENSHOTS("Scanning Screenshots"),
    SCANNING_NON_SCREENSHOTS("Scanning Non-Screenshots"),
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
    val duplicateBytes: Long = 0L,
    val failedImages: Int = 0,
    val currentFileName: String? = null,
    val currentFolderLabel: String? = null,
    val scanningSpeedImgPerSec: Int = 0,
    val timeRemainingSeconds: Int = 0,
    val pendingHashCount: Int = 0,
    val pendingOcrCount: Int = 0,
    val pendingCategoryCount: Int = 0,
    val screenshotsCount: Int = 0,
    val nonScreenshotsCount: Int = 0,
    val elapsedMillis: Long = 0L,
    val discoveryFraction: Float? = null,
    val statusMessage: String = "Ready to scan",
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val lastCompletedTimestampMs: Long? = null
) {
    val isDiscoveringPhase: Boolean
        get() = state == ScanState.DISCOVERING ||
            phase == ScanPhase.DISCOVERING_IMAGES ||
            phase == ScanPhase.SCANNING_SCREENSHOTS ||
            phase == ScanPhase.SCANNING_NON_SCREENSHOTS ||
            phase == ScanPhase.INDEXING

    val progressFraction: Float
        get() = when {
            isDiscoveringPhase && discoveryFraction != null -> discoveryFraction.coerceIn(0f, 1f)
            totalDiscovered > 0 -> (imagesProcessed.toFloat() / totalDiscovered.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100).toInt()

    /**
     * Returns a copy whose Discovered / Processed / Pending counters and active file metadata
     * satisfy the lock-step invariant `imagesProcessed + pendingAnalysis == totalDiscovered`.
     */
    fun withLockStepCounters(
        discovered: Int = totalDiscovered,
        processed: Int = imagesProcessed,
        fileName: String? = currentFileName,
        folderLabel: String? = currentFolderLabel,
        nextPhase: ScanPhase = phase,
        nextState: ScanState = state,
        nextDiscoveryFraction: Float? = discoveryFraction,
        nextElapsedMillis: Long = elapsedMillis
    ): ScanProgressInfo {
        val safeDiscovered = discovered.coerceAtLeast(0)
        val safeProcessed = processed.coerceIn(0, safeDiscovered)
        val safePending = (safeDiscovered - safeProcessed).coerceAtLeast(0)
        val folder = folderLabel?.takeIf { it.isNotBlank() }
        val file = fileName?.takeIf { it.isNotBlank() }
        val nextStatus = when {
            folder != null && file != null -> "$folder • $file"
            file != null -> file
            else -> statusMessage
        }
        return copy(
            state = nextState,
            phase = nextPhase,
            totalDiscovered = safeDiscovered,
            imagesProcessed = safeProcessed,
            pendingAnalysis = safePending,
            currentFileName = fileName,
            currentFolderLabel = folderLabel,
            discoveryFraction = nextDiscoveryFraction,
            elapsedMillis = nextElapsedMillis.coerceAtLeast(0L),
            statusMessage = nextStatus
        )
    }
}

/**
 * Pure formatting and MediaStore folder/pace helpers for real-time scan pipeline feedback.
 */
object ScanTelemetryFormatter {

    fun extractFolderLabel(
        filePath: String?,
        relativePath: String?,
        bucketName: String? = null
    ): String {
        val normPath = filePath.orEmpty().trim().replace('\\', '/')
        val normRel = relativePath.orEmpty().trim().replace('\\', '/')
        val cleanBucket = bucketName.orEmpty().trim()
        val combined = "$normRel|$normPath|$cleanBucket".lowercase(Locale.ROOT)

        return when {
            combined.contains("whatsapp") -> "WhatsApp"
            combined.contains("screenshot") -> "Screenshots"
            combined.contains("/dcim/camera") ||
                normRel.trim('/').equals("DCIM/Camera", ignoreCase = true) ||
                cleanBucket.equals("Camera", ignoreCase = true) -> "Camera"
            combined.contains("/download") ||
                cleanBucket.equals("Download", ignoreCase = true) ||
                cleanBucket.equals("Downloads", ignoreCase = true) -> "Downloads"
            combined.contains("instagram") -> "Instagram"
            combined.contains("telegram") -> "Telegram"
            combined.contains("snapchat") -> "Snapchat"
            combined.contains("/pins") || cleanBucket.equals("Pins", ignoreCase = true) -> "Pins"
            cleanBucket.isNotBlank() -> cleanBucket
            else -> {
                val relSeg = normRel.trim('/').split('/').lastOrNull { it.isNotBlank() }
                if (!relSeg.isNullOrBlank()) {
                    relSeg
                } else {
                    val pathSegments = normPath.split('/').filter { it.isNotBlank() }
                    if (pathSegments.size >= 2) pathSegments[pathSegments.size - 2] else "Device Library"
                }
            }
        }
    }

    fun computeSpeedAndEta(
        processedCount: Int,
        totalCount: Int,
        elapsedMs: Long
    ): Pair<Int, Int> {
        if (processedCount <= 0 || totalCount <= 0) return 0 to 0
        val effectiveElapsedSec = (elapsedMs.coerceAtLeast(200L)) / 1000.0
        val speed = (processedCount / effectiveElapsedSec).toInt().coerceAtLeast(1)
        val remaining = (totalCount - processedCount).coerceAtLeast(0)
        val etaSec = if (remaining > 0 && speed > 0) {
            kotlin.math.ceil(remaining / speed.toDouble()).toInt().coerceAtLeast(1)
        } else 0
        return speed to etaSec
    }

    fun phaseHeadline(
        phase: ScanPhase,
        folderLabel: String?
    ): String {
        val cleanFolder = folderLabel?.trim().takeIf { !it.isNullOrBlank() }
        return when (phase) {
            ScanPhase.SCANNING_SCREENSHOTS -> "Scanning Screenshots..."
            ScanPhase.SCANNING_NON_SCREENSHOTS -> "Scanning Non-Screenshots..."
            ScanPhase.CATEGORY_DISCOVERY -> "Organizing Smart Categories..."
            ScanPhase.FINALIZING -> "Finalizing Library Index..."
            ScanPhase.DISCOVERING_IMAGES,
            ScanPhase.INDEXING,
            ScanPhase.OCR_PROCESSING,
            ScanPhase.AI_IMAGE_ANALYSIS,
            ScanPhase.CLASSIFICATION,
            ScanPhase.SEARCH_INDEXING,
            ScanPhase.IDLE -> when (cleanFolder) {
                null -> "Scanning Device Library..."
                "Camera" -> "Scanning Camera Photos..."
                "WhatsApp" -> "Scanning WhatsApp Media..."
                "Screenshots" -> "Scanning Screenshots..."
                "Downloads" -> "Scanning Downloads..."
                else -> "Scanning $cleanFolder..."
            }
        }
    }

    fun formatElapsedClock(elapsedMs: Long): String {
        val totalSeconds = (elapsedMs.coerceAtLeast(0L) / 1000L).toInt()
        val hours = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatDurationCompact(seconds: Int): String {
        if (seconds <= 0) return ""
        val mins = seconds / 60
        val remSecs = seconds % 60
        return when {
            mins == 0 -> "${remSecs}s"
            remSecs == 0 -> "${mins}m"
            else -> "${mins}m ${remSecs}s"
        }
    }

    fun formatProgressSubtitle(info: ScanProgressInfo): String {
        val prefix = when (info.phase) {
            ScanPhase.SCANNING_SCREENSHOTS -> "Indexing screenshots..."
            ScanPhase.SCANNING_NON_SCREENSHOTS -> "Indexing Camera, WhatsApp & Downloads..."
            ScanPhase.DISCOVERING_IMAGES,
            ScanPhase.INDEXING -> "Scanning storage folders..."
            ScanPhase.OCR_PROCESSING -> "Extracting text & receipts..."
            ScanPhase.AI_IMAGE_ANALYSIS,
            ScanPhase.CLASSIFICATION -> "Analyzing photo metadata..."
            ScanPhase.CATEGORY_DISCOVERY -> "Organizing smart categories..."
            ScanPhase.SEARCH_INDEXING -> "Updating semantic search..."
            ScanPhase.FINALIZING -> "Finalizing index..."
            ScanPhase.IDLE -> "Processing library..."
        }
        val sb = StringBuilder("$prefix ${info.progressPercent}%")
        if (info.scanningSpeedImgPerSec > 0) {
            sb.append(" • ${info.scanningSpeedImgPerSec} img/sec")
        }
        val showEta = info.timeRemainingSeconds > 0 &&
            !(info.phase == ScanPhase.CATEGORY_DISCOVERY && info.pendingAnalysis == 0)
        if (showEta) {
            sb.append(" • ${formatDurationCompact(info.timeRemainingSeconds)} remaining")
        }
        return sb.toString()
    }

    fun formatBytesCompact(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
            mb >= 1.0 -> "${mb.toInt().coerceAtLeast(1)} MB"
            kb >= 1.0 -> "${kb.toInt().coerceAtLeast(1)} KB"
            else -> "$bytes B"
        }
    }

    fun formatLastSyncedText(
        timestampMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (timestampMs == null || timestampMs <= 0L) {
            return "Ready to scan device"
        }
        val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calThen = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameDay = calNow.get(Calendar.YEAR) == calThen.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)
        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yesterdayCal.get(Calendar.YEAR) == calThen.get(Calendar.YEAR) &&
            yesterdayCal.get(Calendar.DAY_OF_YEAR) == calThen.get(Calendar.DAY_OF_YEAR)

        return when {
            sameDay -> "Last synced: Today, ${timeFmt.format(Date(timestampMs))}"
            isYesterday -> "Last synced: Yesterday, ${timeFmt.format(Date(timestampMs))}"
            else -> {
                val dateFmt = SimpleDateFormat("MMM d, h:mm a", Locale.US)
                "Last synced: ${dateFmt.format(Date(timestampMs))}"
            }
        }
    }
}
