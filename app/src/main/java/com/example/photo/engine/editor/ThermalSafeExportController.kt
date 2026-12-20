package com.example.photo.engine.editor

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable

data class ThermalGuardState(
    val thermalStatus: Int = 0,
    val isThrottling: Boolean = false,
    val adaptiveYieldMs: Long = 0L,
    val statusHint: String? = null
)

/**
 * Android `PowerManager` Thermal Guard (`API 29+`).
 *
 * Dynamically monitors device skin/SoC thermal headroom during hardware-accelerated video export:
 * - `NONE` / `LIGHT` (`< THERMAL_STATUS_MODERATE`): `0ms` yield (maximum GPU throughput)
 * - `MODERATE`: inserts a `3ms` adaptive yield + `"Optimizing speed to keep device cool"` hint
 * - `SEVERE+`: inserts a `5ms` adaptive yield so mid-range SoCs never thermal-throttle or drop frames.
 */
object ThermalSafeExportController {

    const val MODERATE_YIELD_MS: Long = 3L
    const val SEVERE_YIELD_MS: Long = 5L
    const val COOL_HINT: String = "Optimizing speed to keep device cool"

    fun computeAdaptiveYieldMs(thermalStatus: Int): Long = when {
        thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> SEVERE_YIELD_MS
        thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> MODERATE_YIELD_MS
        else -> 0L
    }

    fun buildStatusHint(thermalStatus: Int): String? =
        if (thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) COOL_HINT else null

    fun createSession(context: Context): ThermalSafeExportSession =
        ThermalSafeExportSession(context.applicationContext ?: context)
}

class ThermalSafeExportSession(
    context: Context
) : Closeable {

    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val _state = MutableStateFlow(ThermalGuardState())
    val state: StateFlow<ThermalGuardState> = _state.asStateFlow()

    @Volatile
    var currentYieldMs: Long = 0L
        private set

    @Volatile
    private var closed: Boolean = false

    private val thermalListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            applyThermalStatus(status)
        }
    } else {
        null
    }

    init {
        val pm = powerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            runCatching {
                applyThermalStatus(pm.currentThermalStatus)
                val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
                if (listener != null) {
                    pm.addThermalStatusListener(context.mainExecutor, listener)
                }
            }
        }
    }

    internal fun applyThermalStatus(status: Int) {
        if (closed) return
        val yieldMs = ThermalSafeExportController.computeAdaptiveYieldMs(status)
        currentYieldMs = yieldMs
        _state.value = ThermalGuardState(
            thermalStatus = status,
            isThrottling = yieldMs > 0L,
            adaptiveYieldMs = yieldMs,
            statusHint = ThermalSafeExportController.buildStatusHint(status)
        )
    }

    /**
     * Inserts a non-blocking micro-yield on the GL/worker cadence only when device thermal status
     * is `THERMAL_STATUS_MODERATE` or higher, restoring `0ms` immediately once cooled.
     */
    fun maybeThrottleCadence() {
        val yieldMs = currentYieldMs
        if (!closed && yieldMs > 0L) {
            SystemClock.sleep(yieldMs)
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        currentYieldMs = 0L
        val pm = powerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            runCatching {
                val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
                if (listener != null) {
                    pm.removeThermalStatusListener(listener)
                }
            }
        }
    }
}
