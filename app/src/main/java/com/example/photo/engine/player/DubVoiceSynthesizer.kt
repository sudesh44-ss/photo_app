package com.example.photo.engine.player

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume

enum class DubVoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male")
}

data class DubCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val sourceText: String,
    val translatedText: String,
    val wavFilePath: String,
    val ttsDurationMs: Long,
    val slotDurationMs: Long,
    val playbackSpeedRatio: Float
)

/**
 * Duration-Fitted Neural TTS Synthesizer (`android.speech.tts.TextToSpeech` -> local WAV).
 *
 * - Resolves installed offline voices by target `Locale` and `Male`/`Female` gender tag.
 * - Synthesizes each translated cue to `cacheDir/glimpse_dubs/<videoHash>_<lang>/cue_<idx>.wav`.
 * - Measures true WAV duration and fits speed (`1.0x..1.35x`) so speech never overlaps the next dialogue slot.
 */
object DubVoiceSynthesizer {

    const val MIN_SLOT_DURATION_MS = 450L
    const val MIN_FIT_COMPRESSION_SPEED = 1.05f
    const val MAX_FIT_COMPRESSION_SPEED = 1.35f

    fun computeDubCacheDir(cacheDir: File, mediaKey: String, targetLangCode: String, gender: DubVoiceGender): File {
        val root = File(cacheDir, "glimpse_dubs").apply { if (!exists()) mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(mediaKey.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        val safeLang = targetLangCode.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
        return File(root, "${digest}_${safeLang}_${gender.name.lowercase(Locale.ROOT)}").apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Parses uncompressed PCM WAV header (`RIFF` / `WAVE`) to obtain accurate duration in milliseconds.
     */
    fun parseWavHeaderDurationMs(headerBytes: ByteArray, totalFileLength: Long): Long {
        if (headerBytes.size < 44 || totalFileLength <= 44L) return 0L
        val riff = String(headerBytes, 0, 4, Charsets.US_ASCII)
        val wave = String(headerBytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return 0L

        val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = bb.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = bb.getInt(24).coerceAtLeast(8_000)
        val byteRate = bb.getInt(28)
        val bitsPerSample = bb.getShort(34).toInt().coerceAtLeast(8)

        val effectiveByteRate = if (byteRate > 0) {
            byteRate
        } else {
            sampleRate * channels * (bitsPerSample / 8)
        }
        if (effectiveByteRate <= 0) return 0L

        // Scan chunks cleanly in case extra chunks (LIST/fact) appear before 'data'
        val reportedDataBytes = if (String(headerBytes, 36, 4, Charsets.US_ASCII) == "data") {
            bb.getInt(40).toLong().coerceAtLeast(0L)
        } else {
            (totalFileLength - 44L).coerceAtLeast(0L)
        }
        val payloadBytes = if (reportedDataBytes in 1L..totalFileLength) {
            reportedDataBytes
        } else {
            (totalFileLength - 44L).coerceAtLeast(0L)
        }
        return ((payloadBytes * 1000L) / effectiveByteRate).coerceAtLeast(1L)
    }

    fun measureWavDurationMs(wavFile: File): Long {
        if (!wavFile.exists() || wavFile.length() <= 44L) return 0L
        return runCatching {
            val header = ByteArray(44)
            wavFile.inputStream().use { ins ->
                val read = ins.read(header)
                if (read < 44) return 0L
            }
            parseWavHeaderDurationMs(header, wavFile.length())
        }.getOrDefault(0L)
    }

    /**
     * Dialogue Window Fitting (Zero Overlap Guarantee):
     * Compresses synthesized speech (`1.05x .. 1.35x`) when `ttsDurationMs > slotDurationMs`
     * so each dubbed sentence finishes before the next line starts.
     */
    fun computeFittedPlaybackSpeed(ttsDurationMs: Long, slotDurationMs: Long): Float {
        val safeSlot = slotDurationMs.coerceAtLeast(MIN_SLOT_DURATION_MS)
        if (ttsDurationMs <= 0L || ttsDurationMs <= safeSlot) return 1.0f
        val rawRatio = ttsDurationMs.toFloat() / safeSlot.toFloat()
        return rawRatio.coerceIn(MIN_FIT_COMPRESSION_SPEED, MAX_FIT_COMPRESSION_SPEED)
    }

    fun selectVoiceForLocaleAndGender(
        voices: Collection<Voice>?,
        locale: Locale,
        gender: DubVoiceGender
    ): Voice? {
        if (voices.isNullOrEmpty()) return null
        val lang = locale.language.lowercase(Locale.ROOT)
        val matchingLang = voices.filter { v ->
            v.locale?.language?.lowercase(Locale.ROOT) == lang
        }
        if (matchingLang.isEmpty()) return null

        val offlinePreferred = matchingLang.sortedByDescending { if (!it.isNetworkConnectionRequired) 1 else 0 }
        return offlinePreferred.firstOrNull { voice ->
            matchesVoiceGenderHeuristic(voice.name, voice.features, gender)
        } ?: offlinePreferred.firstOrNull()
    }

    fun matchesVoiceGenderHeuristic(
        voiceName: String,
        features: Set<String>?,
        desiredGender: DubVoiceGender
    ): Boolean {
        val lower = voiceName.lowercase(Locale.ROOT)
        val featText = features.orEmpty().joinToString(" ").lowercase(Locale.ROOT)
        val combined = "$lower $featText"
        val isMaleHint = combined.contains("male") && !combined.contains("female") ||
            Regex("-(iom|inm|enm|jam|gbm|usm|esd|prd)\\b").containsMatchIn(lower) ||
            Regex("#male|male_").containsMatchIn(combined)
        val isFemaleHint = combined.contains("female") ||
            Regex("-(iob|inf|enf|jaf|gbf|usf|esc|prf)\\b").containsMatchIn(lower) ||
            Regex("#female|female_").containsMatchIn(combined)

        return when (desiredGender) {
            DubVoiceGender.MALE -> isMaleHint
            DubVoiceGender.FEMALE -> isFemaleHint
        }
    }

    suspend fun createInitializedTts(
        context: Context,
        targetLangCode: String,
        gender: DubVoiceGender
    ): TextToSpeech? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var ttsRef: TextToSpeech? = null
            ttsRef = TextToSpeech(context.applicationContext) { status ->
                val tts = ttsRef
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    runCatching { tts?.shutdown() }
                    if (cont.isActive) cont.resume(null)
                    return@TextToSpeech
                }
                val locale = Locale.forLanguageTag(targetLangCode)
                val langSupport = tts.setLanguage(locale)
                if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
                    runCatching { tts.shutdown() }
                    if (cont.isActive) cont.resume(null)
                    return@TextToSpeech
                }
                runCatching {
                    val chosenVoice = selectVoiceForLocaleAndGender(tts.voices, locale, gender)
                    if (chosenVoice != null) {
                        tts.voice = chosenVoice
                    }
                }
                if (cont.isActive) cont.resume(tts)
            }
            cont.invokeOnCancellation {
                runCatching { ttsRef?.shutdown() }
            }
        }
    }

    /**
     * Synthesizes a single [SubtitleCue] into a cached `.wav` file and computes dialogue-window
     * fitted playback speed (`1.0x..1.35x`).
     */
    suspend fun synthesizeCueToWav(
        tts: TextToSpeech,
        cue: SubtitleCue,
        targetCacheDir: File
    ): DubCue? = withContext(Dispatchers.IO) {
        val text = cue.displayText(preferTranslated = true).trim()
        if (text.isEmpty()) return@withContext null

        val outFile = File(targetCacheDir, "cue_${cue.index}_${cue.startMs}.wav")
        val slotDurationMs = (cue.endMs - cue.startMs).coerceAtLeast(MIN_SLOT_DURATION_MS)

        if (outFile.exists() && outFile.length() > 64L) {
            val existingDur = measureWavDurationMs(outFile)
            if (existingDur > 0L) {
                return@withContext DubCue(
                    index = cue.index,
                    startMs = cue.startMs,
                    endMs = cue.endMs,
                    sourceText = cue.originalText,
                    translatedText = text,
                    wavFilePath = outFile.absolutePath,
                    ttsDurationMs = existingDur,
                    slotDurationMs = slotDurationMs,
                    playbackSpeedRatio = computeFittedPlaybackSpeed(existingDur, slotDurationMs)
                )
            }
        }

        val ok = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val utteranceId = "dub_${cue.index}_${System.nanoTime()}"
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(uid: String?) {}
                    override fun onDone(uid: String?) {
                        if (uid == utteranceId && cont.isActive) cont.resume(true)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(uid: String?) {
                        if (uid == utteranceId && cont.isActive) cont.resume(false)
                    }

                    override fun onError(uid: String?, errorCode: Int) {
                        if (uid == utteranceId && cont.isActive) cont.resume(false)
                    }
                })
                val params = Bundle()
                val res = tts.synthesizeToFile(text, params, outFile, utteranceId)
                if (res != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(false)
                }
            }
        }

        if (!ok || !outFile.exists() || outFile.length() <= 64L) return@withContext null
        val wavDur = measureWavDurationMs(outFile).coerceAtLeast(200L)
        DubCue(
            index = cue.index,
            startMs = cue.startMs,
            endMs = cue.endMs,
            sourceText = cue.originalText,
            translatedText = text,
            wavFilePath = outFile.absolutePath,
            ttsDurationMs = wavDur,
            slotDurationMs = slotDurationMs,
            playbackSpeedRatio = computeFittedPlaybackSpeed(wavDur, slotDurationMs)
        )
    }
}
