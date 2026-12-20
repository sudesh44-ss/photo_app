package com.example.photo.engine.player

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 100% On-Device Timestamp-Locked Subtitle Translator powered by Google ML Kit Translate.
 *
 * Keeps every `SubtitleCue.startMs` and `SubtitleCue.endMs` untouched while translating cue text
 * between any supported language pair (e.g., Hindi -> Japanese, English -> Hindi, Japanese -> English)
 * and persists the translated `.srt` track into `cacheDir/glimpse_subs/`.
 */
object SubtitleTranslator {

    /**
     * Resolves an ML Kit [TranslateLanguage] code from a short code (`"auto"`, `"ja"`, `"hi"`, etc.).
     */
    fun resolveMlKitLanguage(code: String?, fallbackTextForAuto: String = ""): String {
        val norm = code?.trim()?.lowercase().orEmpty()
        val chosen = if (norm.isBlank() || norm == "auto") {
            SubtitleCueUtils.detectSourceLanguageFromText(fallbackTextForAuto)
        } else {
            norm
        }
        return TranslateLanguage.fromLanguageTag(chosen) ?: TranslateLanguage.ENGLISH
    }

    /**
     * Checks cache first; otherwise downloads the offline translation pack if needed,
     * translates every cue preserving exact timestamps, saves `.srt` cache, and streams progress.
     */
    suspend fun translateCues(
        context: Context,
        mediaKey: String,
        sourceCues: List<SubtitleCue>,
        sourceLanguageCode: String, // "auto" or ML Kit code
        targetLanguageCode: String,
        onProgress: (CaptionProgressState) -> Unit,
        onIncrementalCues: (List<SubtitleCue>) -> Unit = {}
    ): List<SubtitleCue> = withContext(Dispatchers.IO) {
        if (sourceCues.isEmpty()) return@withContext emptyList()

        val sampleForDetection = sourceCues.take(6).joinToString(" ") { it.originalText }
        val resolvedSrc = resolveMlKitLanguage(sourceLanguageCode, sampleForDetection)
        val resolvedDst = resolveMlKitLanguage(targetLanguageCode, "")
        val targetDisplay = SubtitleCueUtils.findLanguageOption(resolvedDst)?.displayName ?: resolvedDst.uppercase()

        if (resolvedSrc == resolvedDst) {
            val identityCues = sourceCues.map { it.copy(translatedText = it.originalText) }
            onIncrementalCues(identityCues)
            onProgress(
                CaptionProgressState(
                    stage = CaptionPipelineStage.READY,
                    progressFraction = 1f,
                    statusMessage = "$targetDisplay captions active (${identityCues.size} lines)"
                )
            )
            return@withContext identityCues
        }

        // Fast-path cache check if cache line count matches source cues
        val cacheFile = SubtitleCueUtils.computeSubtitleCacheFile(
            cacheDir = context.cacheDir,
            mediaKey = mediaKey,
            suffix = "trans_${resolvedSrc}_to_${resolvedDst}"
        )
        if (cacheFile.exists() && cacheFile.length() > 16L) {
            val cachedParsed = SubtitleCueUtils.parseSrtOrVttCues(cacheFile.readText())
            if (cachedParsed.size >= (sourceCues.size * 0.85f).toInt().coerceAtLeast(1)) {
                val mergedCached = sourceCues.mapIndexed { idx, src ->
                    val match = cachedParsed.getOrNull(idx)
                    src.copy(translatedText = match?.originalText ?: src.translatedText)
                }
                onIncrementalCues(mergedCached)
                onProgress(
                    CaptionProgressState(
                        stage = CaptionPipelineStage.READY,
                        progressFraction = 1f,
                        statusMessage = "Loaded cached $targetDisplay translation",
                        isUsingCachedTrack = true
                    )
                )
                return@withContext mergedCached
            }
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(resolvedSrc)
            .setTargetLanguage(resolvedDst)
            .build()
        val translator = Translation.getClient(options)

        try {
            val modelDownloaded = isLanguageModelDownloaded(resolvedDst) && isLanguageModelDownloaded(resolvedSrc)
            if (!modelDownloaded) {
                onProgress(
                    CaptionProgressState(
                        stage = CaptionPipelineStage.DOWNLOADING_MODEL,
                        progressFraction = 0.08f,
                        statusMessage = "Downloading $targetDisplay pack (~30 MB)..."
                    )
                )
            }
            val conditions = DownloadConditions.Builder().build()
            awaitTask(translator.downloadModelIfNeeded(conditions))

            onProgress(
                CaptionProgressState(
                    stage = CaptionPipelineStage.TRANSLATING,
                    progressFraction = 0.15f,
                    statusMessage = "Translating to $targetDisplay..."
                )
            )

            val output = ArrayList<SubtitleCue>(sourceCues.size)
            val total = sourceCues.size.coerceAtLeast(1)
            for ((idx, cue) in sourceCues.withIndex()) {
                currentCoroutineContext().ensureActive()
                val text = cue.originalText.trim()
                val translated = if (text.isEmpty()) {
                    ""
                } else {
                    awaitTask(translator.translate(text)).trim().ifEmpty { text }
                }
                val updatedCue = cue.copy(translatedText = translated)
                output += updatedCue

                if (idx % 3 == 2 || idx == sourceCues.lastIndex) {
                    val snapshot = output.toList() + sourceCues.drop(idx + 1)
                    onIncrementalCues(snapshot)
                    val frac = 0.15f + (0.85f * ((idx + 1).toFloat() / total.toFloat()))
                    val pct = (frac * 100f).toInt().coerceIn(1, 100)
                    onProgress(
                        CaptionProgressState(
                            stage = CaptionPipelineStage.TRANSLATING,
                            progressFraction = frac,
                            statusMessage = "Translating to $targetDisplay... $pct%"
                        )
                    )
                }
            }

            // Cache translated .srt locally for 0ms seeking & reuse
            runCatching {
                val srtPayload = SubtitleCueUtils.serializeToSrt(output, useTranslated = true)
                if (srtPayload.isNotBlank()) {
                    cacheFile.writeText(srtPayload)
                }
            }

            onProgress(
                CaptionProgressState(
                    stage = CaptionPipelineStage.READY,
                    progressFraction = 1f,
                    statusMessage = "$targetDisplay subtitles ready (${output.size} lines)"
                )
            )
            output
        } finally {
            runCatching { translator.close() }
        }
    }

    private suspend fun isLanguageModelDownloaded(langCode: String): Boolean {
        return runCatching {
            val remoteModel = TranslateRemoteModel.Builder(langCode).build()
            awaitTask(RemoteModelManager.getInstance().isModelDownloaded(remoteModel))
        }.getOrDefault(false)
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }.addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }.addOnCanceledListener {
                cont.cancel()
            }
        }
}
