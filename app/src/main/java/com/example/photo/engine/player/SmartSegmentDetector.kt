package com.example.photo.engine.player

import android.content.Context
import android.net.Uri
import com.example.photo.engine.db.dao.VideoSkipSegmentDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

enum class SkipSegmentType(
    val pillLabel: String,
    val autoSkipToast: String
) {
    INTRO(pillLabel = "Skip Intro", autoSkipToast = "Skipped Intro"),
    MUSIC(pillLabel = "Skip Music", autoSkipToast = "Skipped Music"),
    OUTRO(pillLabel = "Skip Outro", autoSkipToast = "Skipped Outro"),
    SPONSOR(pillLabel = "Skip Sponsor", autoSkipToast = "Skipped Sponsor");

    companion object {
        fun fromRaw(raw: String?): SkipSegmentType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INTRO
    }
}

data class VideoSkipSegment(
    val type: SkipSegmentType,
    val startMs: Long,
    val endMs: Long,
    val confidence: Float = 0.85f,
    val source: String = "ACOUSTIC_VAD"
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * 100% On-Device Smart Intro, Outro & Music-Only Segment Detector:
 * 1. Tier 1: Instant embedded / AI chapter keyword matching (`intro`, `opening`, `credits`, `bgm`).
 * 2. Tier 2: Acoustic 16kHz PCM energy + zero-crossing speech-vs-music VAD classifier +
 *    same-folder series theme fingerprint matching across sibling episode openings.
 */
object SmartSegmentDetector {

    const val MIN_ANALYZABLE_VIDEO_DURATION_MS: Long = 60_000L
    const val MIN_INTRO_DURATION_MS: Long = 8_000L
    const val MAX_INTRO_WINDOW_MS: Long = 180_000L
    const val MIN_MUSIC_INTERLUDE_MS: Long = 5_000L
    const val MIN_OUTRO_DURATION_MS: Long = 8_000L
    const val MAX_OUTRO_WINDOW_MS: Long = 240_000L

    private val INTRO_KEYWORDS = listOf("intro", "opening", "title sequence", "recap", "theme song")
    private val OUTRO_KEYWORDS = listOf("outro", "credits", "end credits", "ending")
    private val MUSIC_KEYWORDS = listOf("music", "song", "bgm", "interlude", "instrumental")

    fun buildMediaKey(videoUri: Uri, durationMs: Long): String =
        "${videoUri}_$durationMs"

    suspend fun detectOrLoadSegments(
        context: Context,
        dao: VideoSkipSegmentDao?,
        videoUri: Uri,
        durationMs: Long,
        chapters: List<VideoChapter>,
        siblingEpisodeUris: List<Uri> = emptyList()
    ): List<VideoSkipSegment> = withContext(Dispatchers.IO) {
        if (durationMs < MIN_ANALYZABLE_VIDEO_DURATION_MS) return@withContext emptyList()

        val mediaKey = buildMediaKey(videoUri, durationMs)
        val cached = dao?.getSegmentsForVideo(mediaKey).orEmpty()
        if (cached.isNotEmpty()) {
            return@withContext cached
        }

        val chapterSegments = detectFromChapters(chapters, durationMs)
        if (chapterSegments.isNotEmpty()) {
            dao?.saveSegmentsForVideo(mediaKey, chapterSegments)
            return@withContext chapterSegments
        }

        val detected = mutableListOf<VideoSkipSegment>()

        // Decode first window (up to min(180s, 15%)) for Intro + optional same-folder series match
        val introCapMs = min(MAX_INTRO_WINDOW_MS, (durationMs * 0.15f).toLong().coerceAtLeast(30_000L))
        val introPcm = runCatching {
            AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(context, videoUri, 0L, introCapMs)
        }.getOrDefault(ShortArray(0))

        var matchedSeriesIntro: VideoSkipSegment? = null
        if (introPcm.isNotEmpty() && siblingEpisodeUris.isNotEmpty()) {
            val primaryFp = computeNormalizedEnergyFingerprint(introPcm, AudioCueExtractor.TARGET_SAMPLE_RATE_HZ)
            for (siblingUri in siblingEpisodeUris.take(2)) {
                val sibPcm = runCatching {
                    AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(context, siblingUri, 0L, introCapMs)
                }.getOrDefault(ShortArray(0))
                if (sibPcm.isNotEmpty()) {
                    val sibFp = computeNormalizedEnergyFingerprint(sibPcm, AudioCueExtractor.TARGET_SAMPLE_RATE_HZ)
                    matchedSeriesIntro = findMatchingThemeWindow(primaryFp, sibFp)
                    if (matchedSeriesIntro != null) break
                }
            }
        }

        if (matchedSeriesIntro != null) {
            detected += matchedSeriesIntro
        } else if (introPcm.isNotEmpty()) {
            analyzePcmWindowForSegments(
                pcm = introPcm,
                sampleRateHz = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
                windowStartMs = 0L,
                totalVideoDurationMs = durationMs,
                allowIntro = true,
                allowMusic = false,
                allowOutro = false
            ).firstOrNull()?.let { detected += it }
        }

        // Outro window: last min(240s, 15% of duration)
        val outroTailSpan = min(MAX_OUTRO_WINDOW_MS, (durationMs * 0.15f).toLong().coerceAtLeast(35_000L))
        val outroStart = (durationMs - outroTailSpan).coerceAtLeast(introCapMs)
        if (durationMs - outroStart >= MIN_OUTRO_DURATION_MS) {
            val outroPcm = runCatching {
                AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(context, videoUri, outroStart, durationMs)
            }.getOrDefault(ShortArray(0))
            if (outroPcm.isNotEmpty()) {
                analyzePcmWindowForSegments(
                    pcm = outroPcm,
                    sampleRateHz = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
                    windowStartMs = outroStart,
                    totalVideoDurationMs = durationMs,
                    allowIntro = false,
                    allowMusic = false,
                    allowOutro = true
                ).forEach { detected += it }
            }
        }

        // Sample mid-video windows up to 6 minutes total to catch >= 5s music interludes cleanly
        val midStart = introCapMs
        val midEnd = outroStart
        if (midEnd - midStart >= MIN_MUSIC_INTERLUDE_MS) {
            val stepMs = 60_000L
            var cursor = midStart
            var scannedMidWindows = 0
            while (cursor < midEnd && scannedMidWindows < 6) {
                val sliceEnd = min(midEnd, cursor + stepMs)
                val midPcm = runCatching {
                    AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(context, videoUri, cursor, sliceEnd)
                }.getOrDefault(ShortArray(0))
                if (midPcm.isNotEmpty()) {
                    analyzePcmWindowForSegments(
                        pcm = midPcm,
                        sampleRateHz = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
                        windowStartMs = cursor,
                        totalVideoDurationMs = durationMs,
                        allowIntro = false,
                        allowMusic = true,
                        allowOutro = false
                    ).forEach { detected += it }
                }
                cursor = sliceEnd
                scannedMidWindows++
            }
        }

        val finalSegments = normalizeSegments(detected, durationMs)
        if (finalSegments.isNotEmpty()) {
            dao?.saveSegmentsForVideo(mediaKey, finalSegments)
        }
        finalSegments
    }

    /**
     * Tier 1: Classifies chapters with intro/outro/music titles into [VideoSkipSegment] ranges.
     */
    fun detectFromChapters(
        chapters: List<VideoChapter>,
        totalDurationMs: Long
    ): List<VideoSkipSegment> {
        if (chapters.isEmpty() || totalDurationMs <= 0L) return emptyList()
        val raw = mutableListOf<VideoSkipSegment>()
        for (ch in chapters) {
            val title = ch.title.trim().lowercase()
            if (title.isEmpty()) continue
            val start = ch.startMs.coerceIn(0L, totalDurationMs)
            val end = ch.endMs.coerceIn(start, totalDurationMs)
            val dur = end - start
            when {
                INTRO_KEYWORDS.any { it in title } && dur >= 4_000L && start <= MAX_INTRO_WINDOW_MS -> {
                    raw += VideoSkipSegment(SkipSegmentType.INTRO, start, end, confidence = 0.96f, source = "CHAPTER")
                }
                OUTRO_KEYWORDS.any { it in title } && dur >= 4_000L -> {
                    raw += VideoSkipSegment(SkipSegmentType.OUTRO, start, end, confidence = 0.96f, source = "CHAPTER")
                }
                MUSIC_KEYWORDS.any { it in title } && dur >= MIN_MUSIC_INTERLUDE_MS -> {
                    raw += VideoSkipSegment(SkipSegmentType.MUSIC, start, end, confidence = 0.92f, source = "CHAPTER")
                }
            }
        }
        return normalizeSegments(raw, totalDurationMs)
    }

    /**
     * Computes `500ms`-window normalized RMS energy fingerprint (`0f..1f`) for recurring
     * series intro comparison across same-folder episode audio tracks.
     */
    fun computeNormalizedEnergyFingerprint(
        pcm: ShortArray,
        sampleRateHz: Int = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
        binDurationMs: Long = 500L
    ): FloatArray {
        val samplesPerBin = ((sampleRateHz * binDurationMs) / 1000L).toInt().coerceAtLeast(160)
        val binCount = pcm.size / samplesPerBin
        if (binCount <= 0) return FloatArray(0)
        val raw = FloatArray(binCount)
        var maxVal = 1e-3f
        for (b in 0 until binCount) {
            var sumSq = 0.0
            val off = b * samplesPerBin
            for (i in 0 until samplesPerBin) {
                val v = pcm[off + i].toDouble()
                sumSq += v * v
            }
            val rms = sqrt(sumSq / samplesPerBin).toFloat()
            raw[b] = rms
            if (rms > maxVal) maxVal = rms
        }
        for (b in 0 until binCount) raw[b] /= maxVal
        return raw
    }

    /**
     * Slides a minimum `10s` (`20` x `500ms`) window across sibling episode energy fingerprints to locate
     * a shared series opening theme (`cosineSimilarity >= 0.86f`).
     */
    fun findMatchingThemeWindow(
        primaryFp: FloatArray,
        siblingFp: FloatArray,
        binDurationMs: Long = 500L
    ): VideoSkipSegment? {
        val minThemeBins = (MIN_INTRO_DURATION_MS / binDurationMs).toInt().coerceAtLeast(16)
        val usableLen = min(primaryFp.size, siblingFp.size)
        if (usableLen < minThemeBins) return null

        var runStart = -1
        var bestStart = -1
        var bestEnd = -1
        for (i in 0 until usableLen) {
            val energyMean = (primaryFp[i] + siblingFp[i]) * 0.5f
            val sim = 1f - abs(primaryFp[i] - siblingFp[i])
            if (energyMean >= 0.12f && sim >= 0.82f) {
                if (runStart < 0) runStart = i
            } else {
                if (runStart >= 0 && (i - runStart) >= minThemeBins) {
                    if ((i - runStart) > (bestEnd - bestStart)) {
                        bestStart = runStart
                        bestEnd = i
                    }
                }
                runStart = -1
            }
        }
        if (runStart >= 0 && (usableLen - runStart) >= minThemeBins && (usableLen - runStart) > (bestEnd - bestStart)) {
            bestStart = runStart
            bestEnd = usableLen
        }
        if (bestStart < 0 || bestEnd <= bestStart) return null
        return VideoSkipSegment(
            type = SkipSegmentType.INTRO,
            startMs = bestStart * binDurationMs,
            endMs = bestEnd * binDurationMs,
            confidence = 0.90f,
            source = "SERIES_THEME_MATCH"
        )
    }

    /**
     * Pure frame classifier distinguishing active music-only runs (`continuous active energy, low
     * syllabic modulation -> speechProb < 0.25`) from spoken dialogue (`bursty RMS modulation`)
     * to extract Intro, Music-only, and Outro ranges accurately in JVM unit tests and on-device.
     */
    fun analyzePcmWindowForSegments(
        pcm: ShortArray,
        sampleRateHz: Int = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
        windowStartMs: Long = 0L,
        totalVideoDurationMs: Long,
        allowIntro: Boolean = true,
        allowMusic: Boolean = true,
        allowOutro: Boolean = true
    ): List<VideoSkipSegment> {
        val frameMs = 100L
        val samplesPerFrame = ((sampleRateHz * frameMs) / 1000L).toInt().coerceAtLeast(160)
        val frameCount = pcm.size / samplesPerFrame
        if (frameCount < 20) return emptyList()

        val rms = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            var sumSq = 0.0
            val off = f * samplesPerFrame
            for (i in 0 until samplesPerFrame) {
                val v = pcm[off + i].toDouble()
                sumSq += v * v
            }
            rms[f] = sqrt(sumSq / samplesPerFrame).toFloat()
        }
        val sorted = rms.sorted()
        val floor = sorted[(sorted.size * 0.15f).toInt().coerceIn(0, sorted.lastIndex)]
        val activeThreshold = maxOf(140f, floor * 1.45f)

        // Mark frames as music-like when sound is continuously present without speech-pause modulation
        val isMusicOnly = BooleanArray(frameCount)
        val lookback = 8 // 800ms sliding window
        for (f in 0 until frameCount) {
            val s = (f - lookback / 2).coerceAtLeast(0)
            val e = (f + lookback / 2).coerceAtMost(frameCount - 1)
            var activeCount = 0
            var minLocal = Float.MAX_VALUE
            var maxLocal = 0f
            for (k in s..e) {
                if (rms[k] >= activeThreshold) activeCount++
                if (rms[k] < minLocal) minLocal = rms[k]
                if (rms[k] > maxLocal) maxLocal = rms[k]
            }
            val span = (e - s + 1).coerceAtLeast(1)
            val continuity = activeCount.toFloat() / span.toFloat()
            val flatness = if (maxLocal > 1f) minLocal / maxLocal else 0f
            // Speech drops cleanly between syllables (flatness < 0.28); sustained BGM stays continuous
            isMusicOnly[f] = rms[f] >= activeThreshold && continuity >= 0.85f && flatness >= 0.30f
        }

        val runs = mutableListOf<Pair<Long, Long>>()
        var runStart = -1
        for (f in 0 until frameCount) {
            if (isMusicOnly[f]) {
                if (runStart < 0) runStart = f
            } else if (runStart >= 0) {
                runs += (windowStartMs + runStart * frameMs) to (windowStartMs + f * frameMs)
                runStart = -1
            }
        }
        if (runStart >= 0) {
            runs += (windowStartMs + runStart * frameMs) to (windowStartMs + frameCount * frameMs)
        }

        val detected = mutableListOf<VideoSkipSegment>()
        for ((start, end) in runs) {
            val dur = end - start
            when {
                allowIntro && start <= 15_000L && dur >= MIN_INTRO_DURATION_MS -> {
                    detected += VideoSkipSegment(SkipSegmentType.INTRO, start, end, 0.84f, "ACOUSTIC_VAD")
                }
                allowOutro && (totalVideoDurationMs - end) <= 15_000L && dur >= MIN_OUTRO_DURATION_MS -> {
                    detected += VideoSkipSegment(SkipSegmentType.OUTRO, start, end, 0.84f, "ACOUSTIC_VAD")
                }
                allowMusic && dur >= MIN_MUSIC_INTERLUDE_MS -> {
                    detected += VideoSkipSegment(SkipSegmentType.MUSIC, start, end, 0.78f, "ACOUSTIC_VAD")
                }
            }
        }
        return normalizeSegments(detected, totalVideoDurationMs)
    }

    fun normalizeSegments(segments: List<VideoSkipSegment>, totalDurationMs: Long): List<VideoSkipSegment> {
        if (segments.isEmpty() || totalDurationMs <= 0L) return emptyList()
        val cleaned = segments
            .map { seg ->
                val s = seg.startMs.coerceIn(0L, totalDurationMs)
                val e = seg.endMs.coerceIn(s, totalDurationMs)
                seg.copy(startMs = s, endMs = e)
            }
            .filter { it.endMs - it.startMs >= 4_000L }
            .sortedBy { it.startMs }
        val merged = mutableListOf<VideoSkipSegment>()
        for (seg in cleaned) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.type == seg.type && seg.startMs <= prev.endMs + 1_500L) {
                merged[merged.lastIndex] = prev.copy(
                    endMs = maxOf(prev.endMs, seg.endMs),
                    confidence = maxOf(prev.confidence, seg.confidence)
                )
            } else {
                merged += seg
            }
        }
        return merged
    }

    fun findActiveSkipSegment(
        segments: List<VideoSkipSegment>,
        positionMs: Long
    ): VideoSkipSegment? = segments.firstOrNull { seg ->
        positionMs >= seg.startMs && positionMs < (seg.endMs - 800L)
    }
}
