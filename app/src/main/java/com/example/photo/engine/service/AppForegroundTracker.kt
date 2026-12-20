package com.example.photo.engine.service

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide foreground/background observer backed by [ProcessLifecycleOwner].
 * Used by [AppNotificationRouter] to suppress Android system notification popups while the
 * user is actively inside Glimpse (`isAppInForeground == true`) and route to the system
 * notification panel only when backgrounded or closed.
 */
object AppForegroundTracker : DefaultLifecycleObserver {

    private val attached = AtomicBoolean(false)
    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    fun attach() {
        if (attached.compareAndSet(false, true)) {
            try {
                ProcessLifecycleOwner.get().lifecycle.addObserver(this)
            } catch (_: Throwable) {
                attached.set(false)
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        _isAppInForeground.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        _isAppInForeground.value = false
    }

    internal fun setForegroundForTest(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }
}
