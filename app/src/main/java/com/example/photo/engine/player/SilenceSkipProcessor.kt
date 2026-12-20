package com.example.photo.engine.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class SilenceInterval(
    val startMs: Long,
    val endMs: Long,
    val isVisuallyStatic: Boolean = true
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class SilenceSkipDecision(
    val targetSpeed: Float,
    val isSkippingSilence: Boolean,
    val activeInterval: SilenceInterval? = null
)

/**
 * Feature 1 (Part A): Smart Silence & Boring-Part Skipper (`Study & Lecture Mode`).
 *
 * Uses `AudioCueExtractor` 16kHz PCM VAD lookahead paired with inter-frame visual stillness
 * verification so stretches `>= 2,000ms` without speech or slide/action changes automatically
 * accelerate to `2.5x`, returning immediately to normal speed when speech or scene motion resumes.
 */
object SilenceSkipProcessor {

    const val MIN_SKIP_SILENCE_MS: Long = 2_000L
    const val SILENCE_SKIP_SPEED: Float = 2.5f
    const val SPEECH_LOOKAHEAD_BUFFER_MS: Long = 160L
    const val VISUAL_MOTION_DIFF_THRESHOLD: Float = 18.0f

    fun computeSilentIntervalsFromSpeech(
        speechSegments: List<AudioSpeechSegment>,
        totalDurationMs: Long,
        minSilenceMs: Long = MIN_SKIP_SILENCE_MS,
        leadTrimMs: Long = 220L,
        tailBufferMs: Long = SPEECH_LOOKAHEAD_BUFFER_MS
    ): List<SilenceInterval> {
        if (totalDurationMs < minSilenceMs) return emptyList()
        if (speechSegments.isEmpty()) {
            return listOf(SilenceInterval(0L, totalDurationMs, isVisuallyStatic = true))
        }

        val sorted = speechSegments.sortedBy { it.startMs }
        val gaps = mutableListOf<SilenceInterval>()
        var cursor = 0L

        for (seg in sorted) {
            val rawStart = cursor + if (cursor > 0L) leadTrimMs else 0L
            val rawEnd = (seg.startMs - tailBufferMs).coerceAtLeast(0L)
            if (rawEnd - rawStart >= minSilenceMs) {
                gaps += SilenceInterval(startMs = rawStart, endMs = rawEnd, isVisuallyStatic = true)
            }
            if (seg.endMs > cursor) {
                cursor = seg.endMs
            }
        }

        val tailStart = cursor + leadTrimMs
        if (totalDurationMs - tailStart >= minSilenceMs) {
            gaps += SilenceInterval(startMs = tailStart, endMs = totalDurationMs, isVisuallyStatic = true)
        }
        return gaps
    }

    fun evaluatePlaybackSpeed(
        positionMs: Long,
        normalSpeed: Float,
        intervals: List<SilenceInterval>,
        enabled: Boolean
    ): SilenceSkipDecision {
        if (!enabled || intervals.isEmpty()) {
            return SilenceSkipDecision(targetSpeed = normalSpeed, isSkippingSilence = false, activeInterval = null)
        }
        val active = intervals.firstOrNull { interval ->
            interval.isVisuallyStatic &&
                positionMs >= interval.startMs &&
                positionMs < (interval.endMs - SPEECH_LOOKAHEAD_BUFFER_MS).coerceAtLeast(interval.startMs)
        }
        return if (active != null) {
            SilenceSkipDecision(
                targetSpeed = maxOf(normalSpeed, SILENCE_SKIP_SPEED),
                isSkippingSilence = true,
                activeInterval = active
            )
        } else {
            SilenceSkipDecision(targetSpeed = normalSpeed, isSkippingSilence = false, activeInterval = null)
        }
    }

    internal fun computeNormalizedMeanLumaDiff(a: Bitmap, b: Bitmap): Float {
        val w = minOf(a.width, b.width, 64).coerceAtLeast(8)
        val h = minOf(a.height, b.height, 64).coerceAtLeast(8)
        val sa = Bitmap.createScaledBitmap(a, w, h, false)
        val sb = Bitmap.createScaledBitmap(b, w, h, false)
        val pa = IntArray(w * h)
        val pb = IntArray(w * h)
        sa.getPixels(pa, 0, w, 0, 0, w, h)
        sb.getPixels(pb, 0, w, 0, 0, w, h)
        if (sa !== a && !sa.isRecycled) sa.recycle()
        if (sb !== b && !sb.isRecycled) sb.recycle()

        var sumDiff = 0.0
        for (i in pa.indices) {
            val ca = pa[i]
            val cb = pb[i]
            val la = 0.299f * ((ca shr 16) and 0xFF) + 0.587f * ((ca shr 8) and 0xFF) + 0.114f * (ca and 0xFF)
            val lb = 0.299f * ((cb shr 16) and 0xFF) + 0.587f * ((cb shr 8) and 0xFF) + 0.114f * (cb and 0xFF)
            sumDiff += abs(la - lb)
        }
        return (sumDiff / pa.size.toDouble()).toFloat()
    }

    suspend fun detectSilentAndStaticIntervals(
        context: Context,
        videoUri: Uri,
        filePath: String,
        anchorPositionMs: Long,
        durationMs: Long
    ): List<SilenceInterval> = withContext(Dispatchers.Default) {
        if (durationMs < MIN_SKIP_SILENCE_MS) return@withContext emptyList()
        val appContext = context.applicationContext ?: context
        val windows = AudioCueExtractor.buildPrioritizedChunkWindows(
            totalDurationMs = durationMs,
            anchorPositionMs = anchorPositionMs,
            chunkWindowMs = 24_000L,
            overlapMs = 400L
        )
        val allSpeech = mutableListOf<AudioSpeechSegment>()
        for (w in windows.take(12)) {
            val pcm = AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(
                context = appContext,
                videoUri = videoUri,
                windowStartMs = w.startMs,
                windowEndMs = w.endMs
            ) ?: continue
            allSpeech += AudioCueExtractor.detectVoiceActivitySegments(
                pcmSamples = pcm,
                baseOffsetMs = w.startMs,
                minSilenceSplitMs = 600L
            )
        }

        val candidates = computeSilentIntervalsFromSpeech(
            speechSegments = allSpeech,
            totalDurationMs = durationMs
        )
        if (candidates.isEmpty()) return@withContext emptyList()

        // Verify low inter-frame visual motion inside each long silent candidate
        val retriever = MediaMetadataRetriever()
        return@withContext try {
            if (filePath.isNotBlank() && File(filePath).exists()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(appContext, videoUri)
            }
            candidates.map { gap ->
                val t1 = (gap.startMs + 350L).coerceAtMost(gap.endMs)
                val t2 = (gap.endMs - 350L).coerceAtLeast(t1)
                val f1 = runCatching {
                    retriever.getFrameAtTime(t1 * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                val f2 = runCatching {
                    retriever.getFrameAtTime(t2 * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                val isStatic = if (f1 != null && f2 != null) {
                    val diff = computeNormalizedMeanLumaDiff(f1, f2)
                    diff <= VISUAL_MOTION_DIFF_THRESHOLD
                } else {
                    true
                }
                if (f1 != null && !f1.isRecycled) f1.recycle()
                if (f2 != null && !f2.isRecycled) f2.recycle()
                gap.copy(isVisuallyStatic = isStatic)
            }.filter { it.isVisuallyStatic }
        } catch (_: Throwable) {
            candidates
        } finally {
            runCatching { retriever.release() }
        }
    }
}
