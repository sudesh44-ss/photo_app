package com.example.photo.engine.ingestion

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.player.ClearLogoPrefetchWorker
import com.example.photo.engine.player.ClearLogoRepository
import com.example.photo.engine.player.SeriesMetadataParser

/**
 * Inspects newly indexed MediaStore videos and enqueues background ClearLogo/metadata prefetch
 * strictly for likely commercial movies or series (skipping personal/camera/short/gibberish clips).
 */
object MediaDownloadObserver {

    private const val WORK_PREFIX = "clearlogo_prefetch_"

    fun enqueuePrefetchForNewVideos(
        context: Context,
        newVideos: List<ImageEntity>
    ) {
        if (newVideos.isEmpty()) return
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return

        val seenKeys = HashSet<String>()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        for (video in newVideos) {
            if (!video.isVideo) continue
            if (!SeriesMetadataParser.isLikelyMediaTitle(video.filename, video.durationMs)) {
                continue
            }
            val parsed = SeriesMetadataParser.parse(video.filename, video.bucketName)
            val cacheKey = parsed.normalizedSeriesKey.ifBlank { parsed.cacheSlug }
            if (cacheKey.isBlank() || !seenKeys.add(cacheKey)) continue

            if (ClearLogoRepository.hasCachedEntry(context, cacheKey)) {
                continue
            }

            val input = Data.Builder()
                .putString(ClearLogoPrefetchWorker.KEY_DISPLAY_NAME, video.filename)
                .putString(ClearLogoPrefetchWorker.KEY_CLEAN_TITLE, parsed.cleanTitle)
                .putInt(ClearLogoPrefetchWorker.KEY_SEASON, parsed.seasonNumber ?: 0)
                .putInt(ClearLogoPrefetchWorker.KEY_EPISODE, parsed.episodeNumber ?: 0)
                .build()

            val request = OneTimeWorkRequestBuilder<ClearLogoPrefetchWorker>()
                .setConstraints(constraints)
                .setInputData(input)
                .build()

            workManager.enqueueUniqueWork(
                "$WORK_PREFIX$cacheKey",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
