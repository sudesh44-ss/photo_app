package com.example.photo.engine.performance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates 120FPS UI interaction priority over background AI scanning.
 *
 * Active scrolls, pager swipes, pinch zooms, and screen transitions register a transient
 * source key. Background ML workers call [throttleIfUserInteracting] so heavy inference
 * loops immediately yield 350 ms whenever the user is actively interacting.
 */
object UiInteractionMonitor {

    const val DEFAULT_UI_YIELD_DELAY_MS: Long = 350L

    private val activeSources = ConcurrentHashMap.newKeySet<String>()
    private val _isUserInteracting = MutableStateFlow(false)
    val isUserInteracting: StateFlow<Boolean> = _isUserInteracting.asStateFlow()

    fun setSourceActive(sourceKey: String, active: Boolean) {
        if (sourceKey.isBlank()) return
        if (active) {
            activeSources.add(sourceKey)
        } else {
            activeSources.remove(sourceKey)
        }
        _isUserInteracting.value = activeSources.isNotEmpty()
    }

    fun clearAll() {
        activeSources.clear()
        _isUserInteracting.value = false
    }

    /**
     * Yields background CPU/GPU/NPU work whenever the user is actively scrolling, swiping,
     * zooming, or transitioning screens. Returns how many milliseconds were yielded (0 if idle).
     */
    suspend fun throttleIfUserInteracting(yieldDelayMs: Long = DEFAULT_UI_YIELD_DELAY_MS): Long {
        if (!_isUserInteracting.value || yieldDelayMs <= 0L) return 0L
        var yieldedTotal = 0L
        while (_isUserInteracting.value && yieldedTotal < yieldDelayMs * 4L) {
            delay(yieldDelayMs)
            yieldedTotal += yieldDelayMs
        }
        return yieldedTotal
    }
}

@Composable
fun ObserveUiScrollInteraction(
    isInteracting: Boolean,
    sourceKey: String
) {
    LaunchedEffect(sourceKey, isInteracting) {
        UiInteractionMonitor.setSourceActive(sourceKey, isInteracting)
    }
    DisposableEffect(sourceKey) {
        onDispose {
            UiInteractionMonitor.setSourceActive(sourceKey, false)
        }
    }
}
