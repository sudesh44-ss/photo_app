package com.example.photo.engine.player

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

enum class DubPipelineStage {
    IDLE,
    EXTRACTING_DIALOGUE,
    TRANSLATING,
    SYNTHESIZING_VOICE,
    READY,
    ERROR
}

data class DubbingProgressState(
    val stage: DubPipelineStage = DubPipelineStage.IDLE,
    val progressFraction: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String? = null
) {
    val isActive: Boolean
        get() = stage == DubPipelineStage.EXTRACTING_DIALOGUE ||
            stage == DubPipelineStage.TRANSLATING ||
            stage == DubPipelineStage.SYNTHESIZING_VOICE
}

/**
 * Thermal-aware inter-chunk pacing helper so heavy on-device dubbing stays cool
 * on mid-range devices (e.g., `vivo Y28 5G`) without starving UI rendering.
 */
object DubbingThermalPacing {
    const val MODERATE_COOLDOWN_MS = 200L
    const val SEVERE_COOLDOWN_MS = 350L

    fun resolveCooldownDelayMs(thermalStatus: Int): Long = when {
        thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> SEVERE_COOLDOWN_MS
        thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> MODERATE_COOLDOWN_MS
        else -> 0L
    }

    fun readCurrentThermalCooldownMs(context: Context): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0L
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return 0L
            resolveCooldownDelayMs(pm.currentThermalStatus)
        }.getOrDefault(0L)
    }
}

/**
 * 100% On-Device Any-to-Any Live Video Audio Dubbing Orchestrator.
 *
 * Pipeline:
 * 1. Obtains timestamped source cues from loaded `.srt`/`.vtt` subtitles OR via
 *    [SmartVocalCaptionEngine] (center-channel vocal isolation + VAD + playhead priority).
 * 2. Translates dialogue lines to target language via [SyncedSubtitleTranslator] preserving exact `[startMs, endMs]`.
 * 3. Synthesizes each cue to cached WAV via [DubVoiceSynthesizer] with dialogue-slot time fitting (`1.0x..1.35x`).
 * 4. Emits partial [DubCue] lists incrementally so dubbed playback starts speaking within seconds.
 */
object LiveAudioDubbingEngine {

    /**
     * Orders subtitle cues around [anchorPositionMs] (`player.currentPosition`) forward first
     * so TTS dubbing begins immediately near where the viewer is currently watching.
     */
    fun prioritizeCuesAroundPosition(
        cues: List<SubtitleCue>,
        anchorPositionMs: Long
    ): List<SubtitleCue> {
        if (cues.isEmpty()) return emptyList()
        val sorted = cues.sortedBy { it.startMs }
        val startIdx = sorted.indexOfFirst { it.endMs >= anchorPositionMs }
            .takeIf { it >= 0 } ?: 0
        return buildList(sorted.size) {
            for (i in startIdx until sorted.size) add(sorted[i])
            for (i in 0 until startIdx) add(sorted[i])
        }
    }

    suspend fun generateDubbedTrack(
        context: Context,
        videoUri: Uri,
        mediaKey: String,
        existingCues: List<SubtitleCue>,
        sourceLanguageCode: String,
        targetLanguageCode: String,
        voiceGender: DubVoiceGender,
        durationMs: Long,
        anchorPositionMs: Long,
        defaultSpeechLanguage: CaptionSpeechLanguage = CaptionSpeechLanguage.ENGLISH,
        onProgress: (DubbingProgressState) -> Unit,
        onIncrementalDubCues: (List<DubCue>) -> Unit
    ): List<DubCue> {
        var highWaterProgress = 0f
        fun emitMonotonic(state: DubbingProgressState) {
            if (state.stage == DubPipelineStage.ERROR) {
                onProgress(state)
                return
            }
            val next = if (state.stage == DubPipelineStage.READY) {
                1f
            } else {
                maxOf(highWaterProgress, state.progressFraction.coerceIn(0f, 0.99f))
            }
            highWaterProgress = next
            onProgress(state.copy(progressFraction = next))
        }

        emitMonotonic(
            DubbingProgressState(
                stage = DubPipelineStage.EXTRACTING_DIALOGUE,
                progressFraction = 0.03f,
                statusMessage = "Extracting dialogue timing..."
            )
        )

        val translatedCues = SyncedSubtitleTranslator.translateVideoOrLoadedSubtitles(
            context = context,
            videoUri = videoUri,
            mediaKey = mediaKey,
            existingCues = existingCues,
            sourceLanguageCode = sourceLanguageCode,
            targetLanguageCode = targetLanguageCode,
            durationMs = durationMs,
            anchorPositionMs = anchorPositionMs,
            defaultSpeechLanguage = defaultSpeechLanguage,
            onProgress = { capProg ->
                val raw = capProg.progressFraction.coerceIn(0f, 1f)
                val (mappedStage, mappedFrac) = when (capProg.stage) {
                    CaptionPipelineStage.EXTRACTING_AUDIO ->
                        DubPipelineStage.EXTRACTING_DIALOGUE to (0.03f + raw * 0.12f)
                    CaptionPipelineStage.TRANSCRIBING ->
                        DubPipelineStage.EXTRACTING_DIALOGUE to (0.15f + raw * 0.45f)
                    CaptionPipelineStage.DOWNLOADING_MODEL,
                    CaptionPipelineStage.TRANSLATING ->
                        DubPipelineStage.TRANSLATING to (0.60f + raw * 0.20f)
                    CaptionPipelineStage.READY ->
                        DubPipelineStage.TRANSLATING to 0.80f
                    CaptionPipelineStage.ERROR ->
                        DubPipelineStage.ERROR to 0f
                    else ->
                        DubPipelineStage.EXTRACTING_DIALOGUE to (0.05f + raw * 0.50f)
                }
                emitMonotonic(
                    DubbingProgressState(
                        stage = mappedStage,
                        progressFraction = mappedFrac.coerceIn(0f, if (mappedStage == DubPipelineStage.ERROR) 0f else 0.80f),
                        statusMessage = capProg.statusMessage,
                        errorMessage = capProg.errorMessage
                    )
                )
            },
            onIncrementalCues = {}
        )

        if (translatedCues.isEmpty()) {
            emitMonotonic(
                DubbingProgressState(
                    stage = DubPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "No spoken dialogue available to dub",
                    errorMessage = "Could not extract speech cues (ensure offline speech pack or load .srt)"
                )
            )
            return emptyList()
        }

        val targetLangName = SubtitleCueUtils.findLanguageOption(targetLanguageCode)?.displayName
            ?: targetLanguageCode.uppercase()

        emitMonotonic(
            DubbingProgressState(
                stage = DubPipelineStage.SYNTHESIZING_VOICE,
                progressFraction = 0.80f,
                statusMessage = "Initializing $targetLangName (${voiceGender.label}) TTS voice..."
            )
        )

        val tts = DubVoiceSynthesizer.createInitializedTts(
            context = context,
            targetLangCode = targetLanguageCode,
            gender = voiceGender
        )
        if (tts == null) {
            emitMonotonic(
                DubbingProgressState(
                    stage = DubPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "$targetLangName offline TTS voice missing",
                    errorMessage = "Install $targetLangName Text-to-Speech voice data in Android Settings -> Text-to-speech"
                )
            )
            return emptyList()
        }

        val cacheDirForTrack = DubVoiceSynthesizer.computeDubCacheDir(
            cacheDir = context.cacheDir,
            mediaKey = mediaKey,
            targetLangCode = targetLanguageCode,
            gender = voiceGender
        )

        val prioritized = prioritizeCuesAroundPosition(translatedCues, anchorPositionMs)
        val synthesized = mutableListOf<DubCue>()
        val total = prioritized.size.coerceAtLeast(1)

        try {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            for ((idx, cue) in prioritized.withIndex()) {
                currentCoroutineContext().ensureActive()
                val dub = DubVoiceSynthesizer.synthesizeCueToWav(
                    tts = tts,
                    cue = cue,
                    targetCacheDir = cacheDirForTrack
                )
                if (dub != null) {
                    synthesized += dub
                    if (synthesized.size == 1 || idx % 2 == 1 || idx == prioritized.lastIndex) {
                        onIncrementalDubCues(synthesized.sortedBy { it.startMs })
                    }
                }
                val frac = 0.80f + (0.19f * ((idx + 1).toFloat() / total.toFloat()))
                val pct = (frac * 100f).toInt().coerceIn(80, 99)
                emitMonotonic(
                    DubbingProgressState(
                        stage = DubPipelineStage.SYNTHESIZING_VOICE,
                        progressFraction = frac.coerceIn(0.80f, 0.99f),
                        statusMessage = "Dubbing audio track... $pct%"
                    )
                )
                val cooldownMs = DubbingThermalPacing.readCurrentThermalCooldownMs(context)
                if (cooldownMs > 0L && idx < prioritized.lastIndex) {
                    delay(cooldownMs)
                }
            }
        } finally {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
        }

        val finalSorted = synthesized.sortedBy { it.startMs }
        if (finalSorted.isNotEmpty()) {
            onIncrementalDubCues(finalSorted)
            emitMonotonic(
                DubbingProgressState(
                    stage = DubPipelineStage.READY,
                    progressFraction = 1f,
                    statusMessage = "$targetLangName AI Dubbing active (${finalSorted.size} lines)"
                )
            )
        } else {
            emitMonotonic(
                DubbingProgressState(
                    stage = DubPipelineStage.ERROR,
                    progressFraction = 0f,
                    statusMessage = "TTS synthesis produced no audio",
                    errorMessage = "Verify $targetLangName TTS voice engine is enabled on device"
                )
            )
        }
        return finalSorted
    }
}
