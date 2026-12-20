package com.example.photo.engine.player

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.photo.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Background WorkManager worker that prefetches TVmaze metadata (zero API key) and optional
 * Fanart.tv transparent PNG ClearLogos whenever a likely movie or series file is downloaded.
 */
class ClearLogoPrefetchWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val rawName = inputData.getString(KEY_DISPLAY_NAME).orEmpty()
        val cleanTitle = inputData.getString(KEY_CLEAN_TITLE).orEmpty()
        val season = inputData.getInt(KEY_SEASON, 0).takeIf { it > 0 }
        val episode = inputData.getInt(KEY_EPISODE, 0).takeIf { it > 0 }

        val targetTitle = rawName.ifBlank { cleanTitle }
        if (targetTitle.isBlank()) return@withContext Result.success()

        val parsed = SeriesMetadataParser.parse(targetTitle)
        val cacheKey = parsed.normalizedSeriesKey.ifBlank { parsed.cacheSlug }
        if (ClearLogoRepository.hasCachedEntry(applicationContext, cacheKey)) {
            return@withContext Result.success()
        }

        return@withContext try {
            val prefs = AppPreferences(applicationContext)
            ClearLogoRepository.fetchAndCache(
                context = applicationContext,
                title = targetTitle,
                season = season ?: parsed.seasonNumber,
                episode = episode ?: parsed.episodeNumber,
                appPrefs = prefs
            )
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        } catch (_: Throwable) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    companion object {
        const val KEY_DISPLAY_NAME = "clearlogo_display_name"
        const val KEY_CLEAN_TITLE = "clearlogo_clean_title"
        const val KEY_SEASON = "clearlogo_season"
        const val KEY_EPISODE = "clearlogo_episode"
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
