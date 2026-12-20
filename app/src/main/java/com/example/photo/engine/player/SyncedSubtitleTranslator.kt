package com.example.photo.engine.player

import android.content.Context
import android.net.Uri

/**
 * Timestamp-Locked Any-to-Any Subtitle Translator & Fallback Orchestrator (`100%` On-Device).
 *
 * Uses existing loaded/embedded `.srt`/`.vtt` cues when available, or automatically runs
 * [SmartVocalCaptionEngine] to generate timestamped speech cues on any random video file,
 * then translates every cue via Google ML Kit keeping `[startMs, endMs]` 100% locked.
 */
object SyncedSubtitleTranslator {

    suspend fun translateVideoOrLoadedSubtitles(
        context: Context,
        videoUri: Uri,
        mediaKey: String,
        existingCues: List<SubtitleCue>,
        sourceLanguageCode: String,
        targetLanguageCode: String,
        durationMs: Long,
        anchorPositionMs: Long,
        defaultSpeechLanguage: CaptionSpeechLanguage = CaptionSpeechLanguage.ENGLISH,
        onProgress: (CaptionProgressState) -> Unit,
        onIncrementalCues: (List<SubtitleCue>) -> Unit
    ): List<SubtitleCue> {
        val baseCues = if (existingCues.isNotEmpty()) {
            existingCues
        } else {
            val isAutoSource = sourceLanguageCode.equals("auto", ignoreCase = true)
            val speechLang = when {
                sourceLanguageCode.equals("hi", ignoreCase = true) -> CaptionSpeechLanguage.HINDI
                sourceLanguageCode.equals("en", ignoreCase = true) -> CaptionSpeechLanguage.ENGLISH
                else -> defaultSpeechLanguage
            }
            SmartVocalCaptionEngine.generateSmartCaptions(
                context = context,
                videoUri = videoUri,
                mediaKey = mediaKey,
                speechLanguage = speechLang,
                autoDetectLanguage = isAutoSource,
                durationMs = durationMs,
                anchorPositionMs = anchorPositionMs,
                onProgress = onProgress,
                onIncrementalCues = onIncrementalCues
            )
        }
        if (baseCues.isEmpty()) return emptyList()

        return SubtitleTranslator.translateCues(
            context = context,
            mediaKey = mediaKey,
            sourceCues = baseCues,
            sourceLanguageCode = sourceLanguageCode,
            targetLanguageCode = targetLanguageCode,
            onProgress = onProgress,
            onIncrementalCues = onIncrementalCues
        )
    }

    /**
     * Pure helper verifying active cue sync under subtitle delay offset (`effectiveMs = positionMs + delayMs`).
     */
    fun getSynchronizedCueText(
        cues: List<SubtitleCue>,
        positionMs: Long,
        subtitleDelayMs: Long,
        showTranslated: Boolean
    ): String? {
        return SubtitleCueUtils.findActiveCueText(
            cues = cues,
            positionMs = positionMs,
            delayMs = subtitleDelayMs,
            preferTranslated = showTranslated
        )
    }
}
