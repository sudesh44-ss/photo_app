package com.example.photo.engine.player

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * 100% On-Device Timestamp-Synced Video Dialogue Caption Engine.
 *
 * Extracts `16kHz` mono PCM chunks prioritized around `anchorPositionMs` (`player.currentPosition`),
 * segments spoken phrases via [AudioCueExtractor] VAD (`>= 280ms` pauses), transcribes each spoken window
 * using on-device Android SpeechRecognizer (`EXTRA_AUDIO_SOURCE` PCM pipe on API 33+ with offline preference),
 * streams live incremental captions back immediately, and persists `.srt` cache files for instant seeking.
 */
object VideoCaptionEngine {

    private const val SPEECH_TIMEOUT_PER_SEGMENT_MS = 12_000L
    private val transcriptLocks = ConcurrentHashMap<String, Mutex>()

    fun isSpeechCaptioningSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ||
                SpeechRecognizer.isRecognitionAvailable(context)
        }.getOrDefault(false)
    }

    /**
     * Generates timestamp-synced `[startMs, endMs]` caption cues for the active video audio track.
     * Calls [onIncrementalCues] after every transcribed window so playback renders live subtitles early.
     */
    suspend fun generateCaptionsForVideo(
        context: Context,
        videoUri: Uri,
        mediaKey: String,
        speechLanguage: CaptionSpeechLanguage,
        durationMs: Long,
        anchorPositionMs: Long,
        onProgress: (CaptionProgressState) -> Unit,
        onIncrementalCues: (List<SubtitleCue>) -> Unit
    ): List<SubtitleCue> = withContext(Dispatchers.Default) {
        val lockKey = "${mediaKey}_${speechLanguage.mlKitCode}"
        val videoMutex = transcriptLocks.getOrPut(lockKey) { Mutex() }
        var highWaterProgress = 0f
        fun emitMonotonic(state: CaptionProgressState) {
            if (state.stage == CaptionPipelineStage.ERROR) {
                onProgress(state)
                return
            }
            val next = if (state.stage == CaptionPipelineStage.READY) {
                1f
            } else {
                maxOf(highWaterProgress, state.progressFraction.coerceIn(0f, 0.99f))
            }
            highWaterProgress = next
            onProgress(state.copy(progressFraction = next))
        }

        val cacheFile = SubtitleCueUtils.computeSubtitleCacheFile(
            cacheDir = context.cacheDir,
            mediaKey = mediaKey,
            suffix = "captions_${speechLanguage.mlKitCode}"
        )

        if (!videoMutex.tryLock()) {
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.TRANSCRIBING,
                    progressFraction = 0.15f,
                    statusMessage = "Waiting for active ${speechLanguage.shortLabel} transcription..."
                )
            )
            videoMutex.lock()
        }
        try {
        if (cacheFile.exists() && cacheFile.length() > 16L) {
            val cached = SubtitleCueUtils.parseSrtOrVttCues(cacheFile.readText())
            if (cached.isNotEmpty()) {
                onIncrementalCues(cached)
                emitMonotonic(
                    CaptionProgressState(
                        stage = CaptionPipelineStage.READY,
                        progressFraction = 1f,
                        statusMessage = "Loaded cached ${speechLanguage.shortLabel} captions (${cached.size} lines)",
                        isUsingCachedTrack = true
                    )
                )
                return@withContext cached
            }
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "Direct PCM captioning requires Android 13+",
                    errorMessage = "Audio-pipe SpeechRecognizer requires Android 13 or higher"
                )
            )
            return@withContext emptyList()
        }

        if (!isSpeechCaptioningSupported(context)) {
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "Offline Speech Service not available",
                    errorMessage = "Enable Google Speech Services / Offline speech pack in Android Settings"
                )
            )
            return@withContext emptyList()
        }

        emitMonotonic(
            CaptionProgressState(
                stage = CaptionPipelineStage.EXTRACTING_AUDIO,
                progressFraction = 0.04f,
                statusMessage = "Extracting audio track (${speechLanguage.shortLabel})..."
            )
        )

        val resolvedDuration = if (durationMs > 0L) durationMs else AudioCueExtractor.probeMediaDurationMs(context, videoUri)
        if (resolvedDuration <= 0L) {
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "No audio stream found",
                    errorMessage = "Could not detect an audio track in this video"
                )
            )
            return@withContext emptyList()
        }

        val windows = AudioCueExtractor.buildPrioritizedChunkWindows(
            totalDurationMs = resolvedDuration,
            anchorPositionMs = anchorPositionMs
        )
        val collectedCues = mutableListOf<SubtitleCue>()
        var nextCueIndex = 1
        val totalWindows = windows.size.coerceAtLeast(1)

        for ((wIdx, win) in windows.withIndex()) {
            currentCoroutineContext().ensureActive()

            val startFrac = (0.15f + 0.84f * (wIdx.toFloat() / totalWindows.toFloat())).coerceIn(0.15f, 0.99f)
            val basePct = (startFrac * 100f).toInt().coerceIn(15, 99)
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.TRANSCRIBING,
                    progressFraction = startFrac,
                    statusMessage = "Transcribing dialogue (${speechLanguage.shortLabel})... $basePct%"
                )
            )

            val pcm = AudioCueExtractor.decodeAudioWindowTo16kMonoPcm(
                context = context,
                videoUri = videoUri,
                windowStartMs = win.startMs,
                windowEndMs = win.endMs
            )
            if (pcm.isEmpty()) continue

            val segments = SmartVocalCaptionEngine.extractVocalSpeechSegments(
                pcm16kMono = pcm,
                sampleRateHz = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
                baseOffsetMs = win.startMs
            ).ifEmpty {
                AudioCueExtractor.detectVoiceActivitySegments(
                    pcmSamples = pcm,
                    sampleRateHz = AudioCueExtractor.TARGET_SAMPLE_RATE_HZ,
                    baseOffsetMs = win.startMs
                )
            }
            if (segments.isEmpty()) continue

            var windowHadNewCues = false
            for (seg in segments) {
                currentCoroutineContext().ensureActive()
                // Avoid duplicate overlapping speech cues across adjacent 400ms overlap regions
                val alreadyCovered = collectedCues.any { existing ->
                    seg.startMs < existing.endMs - 250L && seg.endMs > existing.startMs + 250L
                }
                if (alreadyCovered) continue

                val transcript = transcribePcmSegmentOnDevice(
                    context = context,
                    pcm16Mono16k = seg.pcm16Mono16k,
                    localeTag = speechLanguage.speechLocaleTag
                )
                if (!transcript.isNullOrBlank()) {
                    collectedCues += SubtitleCue(
                        index = nextCueIndex++,
                        startMs = seg.startMs,
                        endMs = seg.endMs,
                        originalText = transcript
                    )
                    windowHadNewCues = true
                }
            }

            if (windowHadNewCues) {
                val sorted = collectedCues.sortedBy { it.startMs }
                onIncrementalCues(sorted)
            }

            val doneFrac = (0.15f + 0.84f * ((wIdx + 1).toFloat() / totalWindows.toFloat())).coerceIn(0.15f, 0.99f)
            val donePct = (doneFrac * 100f).toInt().coerceIn(15, 99)
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.TRANSCRIBING,
                    progressFraction = doneFrac,
                    statusMessage = "Transcribing dialogue (${speechLanguage.shortLabel})... $donePct%"
                )
            )
        }

        val finalSorted = collectedCues.sortedBy { it.startMs }
        if (finalSorted.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    cacheFile.writeText(SubtitleCueUtils.serializeToSrt(finalSorted, useTranslated = false))
                }
            }
            onIncrementalCues(finalSorted)
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.READY,
                    progressFraction = 1f,
                    statusMessage = "${speechLanguage.shortLabel} captions ready (${finalSorted.size} lines)"
                )
            )
        } else {
            emitMonotonic(
                CaptionProgressState(
                    stage = CaptionPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "No spoken dialogue detected",
                    errorMessage = "Could not transcribe speech from audio track (ensure offline ${speechLanguage.shortLabel} voice pack is enabled or load .srt)"
                )
            )
        }
        finalSorted
        } finally {
            videoMutex.unlock()
        }
    }

    /**
     * Streams one 16kHz mono PCM segment into Android 13+ `SpeechRecognizer` via `EXTRA_AUDIO_SOURCE` pipe.
     */
    private suspend fun transcribePcmSegmentOnDevice(
        context: Context,
        pcm16Mono16k: ShortArray,
        localeTag: String
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || pcm16Mono16k.isEmpty()) return null
        val pcmBytes = shortsToLittleEndianBytes(pcm16Mono16k)
        return withTimeoutOrNull(SPEECH_TIMEOUT_PER_SEGMENT_MS) {
            val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return@withTimeoutOrNull null
            val readEnd = pipe[0]
            val writeEnd = pipe[1]

            // Stream raw 16-bit PCM in small chunks on IO thread before EOF
            val writerJob = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                        var offset = 0
                        val chunkBytes = 1024
                        while (offset < pcmBytes.size) {
                            val len = minOf(chunkBytes, pcmBytes.size - offset)
                            out.write(pcmBytes, offset, len)
                            offset += len
                        }
                        out.flush()
                    }
                }
            }

            try {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<String?> { cont ->
                        val recognizer = runCatching {
                            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                            } else {
                                SpeechRecognizer.createSpeechRecognizer(context)
                            }
                        }.getOrNull()

                        if (recognizer == null) {
                            runCatching { readEnd.close() }
                            if (cont.isActive) cont.resume(null)
                            return@suspendCancellableCoroutine
                        }

                        var finished = false
                        fun finish(text: String?) {
                            if (finished) return
                            finished = true
                            runCatching { recognizer.destroy() }
                            runCatching { readEnd.close() }
                            if (cont.isActive) cont.resume(text?.trim()?.takeIf { it.isNotEmpty() })
                        }

                        recognizer.setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {}
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                            override fun onPartialResults(partialResults: Bundle?) {}
                            override fun onError(error: Int) {
                                finish(null)
                            }
                            override fun onResults(results: Bundle?) {
                                val top = results
                                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    ?.firstOrNull()
                                finish(top)
                            }
                        })

                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, AudioCueExtractor.TARGET_SAMPLE_RATE_HZ)
                        }

                        cont.invokeOnCancellation {
                            runCatching { recognizer.cancel() }
                            runCatching { recognizer.destroy() }
                            runCatching { readEnd.close() }
                        }

                        try {
                            recognizer.startListening(intent)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            finish(null)
                        }
                    }
                }
            } finally {
                writerJob.cancel()
                runCatching { readEnd.close() }
            }
        }
    }

    private fun shortsToLittleEndianBytes(samples: ShortArray): ByteArray {
        val out = ByteArrayOutputStream(samples.size * 2)
        for (s in samples) {
            val v = s.toInt()
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }
        return out.toByteArray()
    }
}
