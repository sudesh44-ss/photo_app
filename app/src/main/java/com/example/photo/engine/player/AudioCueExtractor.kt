package com.example.photo.engine.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class AudioSpeechSegment(
    val startMs: Long,
    val endMs: Long,
    val pcm16Mono16k: ShortArray
)

data class AudioChunkWindow(
    val startMs: Long,
    val endMs: Long
)

/**
 * Chunked Audio Cue Extractor (`MediaExtractor` + `MediaCodec` -> `16kHz` mono PCM) with
 * energy-based Voice Activity Detection (`>= 280ms` natural pause splitting) and
 * playhead-first prioritization so captions start streaming around `player.currentPosition`.
 */
object AudioCueExtractor {

    const val TARGET_SAMPLE_RATE_HZ = 16_000
    const val FRAME_DURATION_MS = 20L
    const val MIN_SILENCE_SPLIT_MS = 280L
    const val SPEECH_PADDING_MS = 80L
    const val MIN_SPEECH_SEGMENT_MS = 380L
    const val MAX_SPEECH_SEGMENT_MS = 9_500L
    const val DEFAULT_CHUNK_WINDOW_MS = 12_000L
    const val DEFAULT_CHUNK_OVERLAP_MS = 400L

    /**
     * Orders `12s` extraction windows starting from [anchorPositionMs] forward, then loops back
     * for any earlier portions of the video so active playback shows dialogue first.
     */
    fun buildPrioritizedChunkWindows(
        totalDurationMs: Long,
        anchorPositionMs: Long,
        chunkWindowMs: Long = DEFAULT_CHUNK_WINDOW_MS,
        overlapMs: Long = DEFAULT_CHUNK_OVERLAP_MS
    ): List<AudioChunkWindow> {
        if (totalDurationMs <= 0L) return emptyList()
        val stride = (chunkWindowMs - overlapMs).coerceAtLeast(2_000L)
        val rawWindows = mutableListOf<AudioChunkWindow>()
        var cursor = 0L
        while (cursor < totalDurationMs) {
            val end = min(totalDurationMs, cursor + chunkWindowMs)
            rawWindows += AudioChunkWindow(cursor, end)
            if (end >= totalDurationMs) break
            cursor += stride
        }
        if (rawWindows.isEmpty()) return emptyList()
        val clampedAnchor = anchorPositionMs.coerceIn(0L, totalDurationMs)
        val startIdx = rawWindows.indexOfFirst { clampedAnchor in it.startMs..it.endMs }
            .takeIf { it >= 0 } ?: 0
        return buildList(rawWindows.size) {
            for (i in startIdx until rawWindows.size) add(rawWindows[i])
            for (i in 0 until startIdx) add(rawWindows[i])
        }
    }

    /**
     * Energy-based Voice Activity Detection (VAD) over 16kHz mono PCM samples.
     * Splits utterances at pauses >= `280ms` and enforces `maxSegmentMs` chunking so
     * every speech cue keeps tight `[startMs, endMs]` boundaries.
     */
    fun detectVoiceActivitySegments(
        pcmSamples: ShortArray,
        sampleRateHz: Int = TARGET_SAMPLE_RATE_HZ,
        baseOffsetMs: Long = 0L,
        minSilenceSplitMs: Long = MIN_SILENCE_SPLIT_MS,
        maxSegmentMs: Long = MAX_SPEECH_SEGMENT_MS
    ): List<AudioSpeechSegment> {
        if (pcmSamples.isEmpty() || sampleRateHz <= 0) return emptyList()
        val samplesPerFrame = ((sampleRateHz * FRAME_DURATION_MS) / 1000L).toInt().coerceAtLeast(80)
        val frameCount = pcmSamples.size / samplesPerFrame
        if (frameCount == 0) return emptyList()

        val frameRms = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            var sumSq = 0.0
            val off = f * samplesPerFrame
            for (i in 0 until samplesPerFrame) {
                val s = pcmSamples[off + i].toDouble()
                sumSq += s * s
            }
            frameRms[f] = sqrt(sumSq / samplesPerFrame).toFloat()
        }

        // Dynamic noise floor calibration using the 20th-percentile RMS frame
        val sortedRms = frameRms.sorted()
        val noiseFloor = sortedRms[(sortedRms.size * 0.20f).toInt().coerceIn(0, sortedRms.lastIndex)]
        val speechThreshold = maxOf(260f, noiseFloor * 2.4f)

        val minSilenceFrames = (minSilenceSplitMs / FRAME_DURATION_MS).toInt().coerceAtLeast(1)
        val maxSpeechFrames = (maxSegmentMs / FRAME_DURATION_MS).toInt().coerceAtLeast(minSilenceFrames * 2)
        val minSpeechFrames = (MIN_SPEECH_SEGMENT_MS / FRAME_DURATION_MS).toInt().coerceAtLeast(1)
        val padFrames = (SPEECH_PADDING_MS / FRAME_DURATION_MS).toInt().coerceAtLeast(0)

        val segments = mutableListOf<AudioSpeechSegment>()
        var inSpeech = false
        var speechStartFrame = 0
        var lastActiveFrame = 0
        var silentRun = 0

        fun flushSegment(startFrameRaw: Int, endFrameExclusiveRaw: Int) {
            val lenFrames = endFrameExclusiveRaw - startFrameRaw
            if (lenFrames < minSpeechFrames) return
            val sFrame = (startFrameRaw - padFrames).coerceAtLeast(0)
            val eFrame = (endFrameExclusiveRaw + padFrames).coerceAtMost(frameCount)
            val sSample = sFrame * samplesPerFrame
            val eSample = (eFrame * samplesPerFrame).coerceAtMost(pcmSamples.size)
            if (eSample <= sSample) return
            val startMs = baseOffsetMs + (sFrame * FRAME_DURATION_MS)
            val endMs = baseOffsetMs + (eFrame * FRAME_DURATION_MS)
            segments += AudioSpeechSegment(
                startMs = startMs,
                endMs = endMs,
                pcm16Mono16k = pcmSamples.copyOfRange(sSample, eSample)
            )
        }

        for (f in 0 until frameCount) {
            val isActive = frameRms[f] >= speechThreshold
            if (isActive) {
                if (!inSpeech) {
                    inSpeech = true
                    speechStartFrame = f
                }
                lastActiveFrame = f
                silentRun = 0
                if ((f - speechStartFrame) >= maxSpeechFrames) {
                    flushSegment(speechStartFrame, f + 1)
                    inSpeech = false
                    silentRun = 0
                }
            } else if (inSpeech) {
                silentRun++
                if (silentRun >= minSilenceFrames) {
                    flushSegment(speechStartFrame, lastActiveFrame + 1)
                    inSpeech = false
                    silentRun = 0
                }
            }
        }
        if (inSpeech) {
            flushSegment(speechStartFrame, lastActiveFrame + 1)
        }
        return segments
    }

    /**
     * Decodes a window `[windowStartMs, windowEndMs]` from [videoUri] into `16kHz` mono 16-bit PCM.
     */
    suspend fun decodeAudioWindowTo16kMonoPcm(
        context: Context,
        videoUri: Uri,
        windowStartMs: Long,
        windowEndMs: Long
    ): ShortArray = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext ShortArray(0)
            extractor.selectTrack(audioTrackIndex)
            if (windowStartMs > 0L) {
                extractor.seekTo(windowStartMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext ShortArray(0)
            var srcSampleRate = audioFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var srcChannels = audioFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val expectedSamples = (((windowEndMs - windowStartMs).coerceAtLeast(1000L) * TARGET_SAMPLE_RATE_HZ) / 1000L)
                .toInt().coerceAtMost(TARGET_SAMPLE_RATE_HZ * 60)
            val collected = ArrayList<Short>(expectedSamples)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val endUs = windowEndMs * 1000L
            val startUs = windowStartMs * 1000L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        val ptsUs = extractor.sampleTime
                        if (sampleSize < 0 || (endUs > 0L && ptsUs > endUs + 250_000L)) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        srcSampleRate = newFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, srcSampleRate)
                        srcChannels = newFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, srcChannels)
                    }
                    outIdx >= 0 -> {
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                        if (info.size > 0 && info.presentationTimeUs >= startUs - 100_000L) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val frameCount = shortBuf.remaining() / srcChannels.coerceAtLeast(1)
                                if (frameCount > 0) {
                                    val ch = srcChannels.coerceAtLeast(1)
                                    val isolated = if (ch == 1) {
                                        ShortArray(frameCount) { shortBuf.get() }
                                    } else {
                                        val interleaved = ShortArray(frameCount * ch) { shortBuf.get() }
                                        VocalIsolationDsp.extractCenterVocalChannel(interleaved, ch)
                                    }
                                    appendResampled16k(isolated, srcSampleRate, collected)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.presentationTimeUs > endUs + 100_000L) {
                            outputDone = true
                        }
                    }
                }
            }
            val raw16k = collected.toShortArray()
            VocalIsolationDsp.applyVocalBandPassAndNormalize(raw16k, TARGET_SAMPLE_RATE_HZ)
        } catch (_: Throwable) {
            ShortArray(0)
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    /**
     * Queries audio duration in milliseconds directly from the media container when player duration isn't cached yet.
     */
    fun probeMediaDurationMs(context: Context, videoUri: Uri): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, videoUri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    val us = fmt.getLong(MediaFormat.KEY_DURATION)
                    if (us > 0L) return us / 1000L
                }
            }
            0L
        } catch (_: Throwable) {
            0L
        } finally {
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun appendResampled16k(mono: ShortArray, srcRate: Int, dest: ArrayList<Short>) {
        if (mono.isEmpty() || srcRate <= 0) return
        if (srcRate == TARGET_SAMPLE_RATE_HZ) {
            for (s in mono) dest.add(s)
            return
        }
        val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE_HZ.toDouble()
        val outLen = (mono.size / ratio).roundToInt().coerceAtLeast(1)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, mono.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, mono.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            val sample = mono[idx0] + ((mono[idx1] - mono[idx0]) * frac)
            dest.add(sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultVal: Int): Int {
        return try {
            if (containsKey(key)) getInteger(key) else defaultVal
        } catch (_: Throwable) {
            defaultVal
        }
    }
}
