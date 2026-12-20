package com.example.photo.engine.player

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import java.io.File
import kotlin.math.abs

/**
 * Dynamic BGM Ducking & Synced Dual-Stream Playback Mixer (`100%` On-Device).
 *
 * - Smoothly attenuates the original video audio stream (`0.22f` during active dialogue cues at
 *   default `25%` BGM setting, rising smoothly to `0.75f` during non-dialogue music/action scenes).
 * - Schedules and speed-syncs synthesized [DubCue] WAV files against
 *   `effectivePositionMs = player.currentPosition + audioDelayMs` and current playback speed (`0.5x..2.0x`).
 */
class DubbedAudioMixer {

    private var activePlayer: MediaPlayer? = null
    private var activeCueIndex: Int = -1
    private var currentDuckedBgmGain: Float = 0.75f

    fun syncFrame(
        playerPositionMs: Long,
        audioDelayMs: Long,
        isPlaying: Boolean,
        playerSpeed: Float,
        cues: List<DubCue>,
        originalBgmVolume: Float,
        onApplyOriginalVideoVolume: (Float) -> Unit
    ) {
        val effectivePosMs = playerPositionMs + audioDelayMs
        val activeCue = findActiveDubCue(cues, playerPositionMs, audioDelayMs)
        val inDialogue = activeCue != null && isPlaying

        val targetGain = computeTargetBgmGain(
            isInDialogueWindow = inDialogue,
            originalBgmVolume = originalBgmVolume
        )
        currentDuckedBgmGain = stepSmoothDuckingGain(currentDuckedBgmGain, targetGain)
        onApplyOriginalVideoVolume(currentDuckedBgmGain)

        if (!isPlaying) {
            pauseCurrentDub()
            return
        }

        if (activeCue == null) {
            if (activeCueIndex != -1) {
                stopCurrentDub()
            }
            return
        }

        val combinedSpeed = (activeCue.playbackSpeedRatio * playerSpeed.coerceIn(0.5f, 2.0f))
            .coerceIn(0.5f, 2.5f)
        val offsetIntoCueMs = ((effectivePosMs - activeCue.startMs) * activeCue.playbackSpeedRatio)
            .toLong()
            .coerceAtLeast(0L)

        if (activeCue.index != activeCueIndex || activePlayer == null) {
            playCueFromOffset(activeCue, offsetIntoCueMs.toInt(), combinedSpeed)
        } else {
            val mp = activePlayer ?: return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    abs((mp.playbackParams.speed) - combinedSpeed) > 0.04f
                ) {
                    mp.playbackParams = PlaybackParams().setSpeed(combinedSpeed)
                }
                if (!mp.isPlaying && offsetIntoCueMs < activeCue.ttsDurationMs - 80L) {
                    mp.start()
                }
            }
        }
    }

    private fun playCueFromOffset(cue: DubCue, seekMs: Int, speed: Float) {
        stopCurrentDub()
        val wavFile = File(cue.wavFilePath)
        if (!wavFile.exists() || wavFile.length() <= 44L) return

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(wavFile.absolutePath)
            mp.prepare()
            if (seekMs > 60 && seekMs < mp.duration - 80) {
                mp.seekTo(seekMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mp.playbackParams = PlaybackParams().setSpeed(speed)
            }
            mp.setOnCompletionListener { completed ->
                if (completed === activePlayer) {
                    activeCueIndex = -1
                    runCatching { completed.release() }
                    activePlayer = null
                }
            }
            mp.start()
            activePlayer = mp
            activeCueIndex = cue.index
        } catch (_: Throwable) {
            runCatching { mp.release() }
            activePlayer = null
            activeCueIndex = -1
        }
    }

    fun pauseCurrentDub() {
        runCatching {
            val mp = activePlayer
            if (mp != null && mp.isPlaying) {
                mp.pause()
            }
        }
    }

    fun stopCurrentDub() {
        val mp = activePlayer
        activePlayer = null
        activeCueIndex = -1
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
    }

    fun reset(onRestoreOriginalVideoVolume: (Float) -> Unit) {
        stopCurrentDub()
        currentDuckedBgmGain = 1.0f
        onRestoreOriginalVideoVolume(1.0f)
    }

    companion object {
        const val DEFAULT_ORIGINAL_BGM_VOLUME = 0.25f
        const val ACTIVE_DIALOGUE_DUCK_GAIN = 0.22f
        const val NON_DIALOGUE_BGM_RISE_GAIN = 0.75f

        /**
         * Finds the [DubCue] matching `effectivePositionMs = positionMs + audioDelayMs`.
         */
        fun findActiveDubCue(
            cues: List<DubCue>,
            positionMs: Long,
            audioDelayMs: Long = 0L
        ): DubCue? {
            if (cues.isEmpty()) return null
            val effectiveMs = positionMs + audioDelayMs
            var lo = 0
            var hi = cues.lastIndex
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val cue = cues[mid]
                if (effectiveMs < cue.startMs) {
                    hi = mid - 1
                } else if (effectiveMs > cue.endMs) {
                    lo = mid + 1
                } else {
                    return cue
                }
            }
            return cues.firstOrNull { effectiveMs in it.startMs..it.endMs }
        }

        /**
         * Dynamic Ducking Envelope:
         * - At default `originalBgmVolume = 0.25f`: `0.22f` during active dialogue, `0.75f` during music/action scenes.
         * - At `originalBgmVolume = 0f` (muted): returns `0f` always.
         * - Scales cleanly for user slider adjustments across `0%..100%`.
         */
        fun computeTargetBgmGain(
            isInDialogueWindow: Boolean,
            originalBgmVolume: Float
        ): Float {
            val userVol = originalBgmVolume.coerceIn(0f, 1f)
            if (userVol <= 0.005f) return 0f
            val scaleFactor = userVol / DEFAULT_ORIGINAL_BGM_VOLUME
            return if (isInDialogueWindow) {
                (ACTIVE_DIALOGUE_DUCK_GAIN * scaleFactor).coerceIn(0f, userVol.coerceAtLeast(ACTIVE_DIALOGUE_DUCK_GAIN).coerceAtMost(1f))
            } else {
                (NON_DIALOGUE_BGM_RISE_GAIN * scaleFactor.coerceAtMost(1.333f)).coerceIn(0f, 1f)
            }
        }

        fun stepSmoothDuckingGain(
            currentGain: Float,
            targetGain: Float,
            alpha: Float = 0.24f
        ): Float {
            val next = currentGain + (targetGain - currentGain) * alpha.coerceIn(0.05f, 1.0f)
            return if (abs(targetGain - next) < 0.01f) targetGain else next.coerceIn(0f, 1f)
        }
    }
}
