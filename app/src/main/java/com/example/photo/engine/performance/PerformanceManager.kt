package com.example.photo.engine.performance

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/**
 * Snapshot of current device hardware and resource conditions.
 */
data class DeviceResourceState(
    val isCharging: Boolean,
    val batteryPercentage: Int,
    val isPowerSaveMode: Boolean,
    val isLowMemory: Boolean,
    val availableMemoryMb: Long,
    val isThermalThrottling: Boolean,
    val isLightThermalWarm: Boolean = isThermalThrottling
)

/**
 * Runtime execution constraints adapted to resource conditions.
 */
data class ExecutionPolicy(
    val shouldPauseAnalysis: Boolean,
    val batchSize: Int,
    val allowDeepVisualAi: Boolean,
    val pauseReason: String?,
    val thermalYieldDelayMs: Long = 0L
)

/**
 * Performance Manager that monitors device battery, thermals, and RAM
 * to throttle background work and ensure responsiveness on lower-end devices.
 */
class PerformanceManager(private val context: Context) {

    /**
     * Inspects active system state.
     */
    fun checkResourceState(): DeviceResourceState {
        // Battery status
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, batteryFilter)

        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 50
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: 100
        val batteryPct = if (scale > 0) ((level.toFloat() / scale.toFloat()) * 100).toInt() else 50

        // Power save mode
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = powerManager?.isPowerSaveMode ?: false

        // RAM status
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)

        val availMb = memoryInfo.availMem / (1024 * 1024)
        val isLowMem = memoryInfo.lowMemory || availMb < 250 // Below 250MB free is considered low

        // Thermal status
        var isThermal = false
        var isLightWarm = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            val thermalStatus = powerManager.currentThermalStatus
            isLightWarm = thermalStatus >= PowerManager.THERMAL_STATUS_LIGHT
            isThermal = thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        }

        return DeviceResourceState(
            isCharging = isCharging,
            batteryPercentage = batteryPct,
            isPowerSaveMode = isPowerSave,
            isLowMemory = isLowMem,
            availableMemoryMb = availMb,
            isThermalThrottling = isThermal,
            isLightThermalWarm = isLightWarm
        )
    }

    /**
     * Derives execution policy respecting user preferences and hardware state.
     */
    fun determinePolicy(
        resourceState: DeviceResourceState,
        chargingOnlyPreference: Boolean = false,
        batterySaverPreference: Boolean = true,
        thermalRestrictionPreference: Boolean = true,
        configuredAnalysisMode: String = "Balanced",
        allowAutoPause: Boolean = true
    ): ExecutionPolicy = resolvePolicy(
        resourceState = resourceState,
        chargingOnlyPreference = chargingOnlyPreference,
        batterySaverPreference = batterySaverPreference,
        thermalRestrictionPreference = thermalRestrictionPreference,
        configuredAnalysisMode = configuredAnalysisMode,
        allowAutoPause = allowAutoPause
    )

    companion object {
        const val COOPERATIVE_THERMAL_YIELD_MS = 40L

        fun computeThermalYieldDelayMs(
            isCharging: Boolean,
            isLightThermalWarm: Boolean
        ): Long = if (!isCharging && isLightThermalWarm) COOPERATIVE_THERMAL_YIELD_MS else 0L

        fun resolvePolicy(
            resourceState: DeviceResourceState,
            chargingOnlyPreference: Boolean = false,
            batterySaverPreference: Boolean = true,
            thermalRestrictionPreference: Boolean = true,
            configuredAnalysisMode: String = "Balanced",
            allowAutoPause: Boolean = true
        ): ExecutionPolicy {
            if (chargingOnlyPreference && !resourceState.isCharging) {
                return ExecutionPolicy(
                    shouldPauseAnalysis = true,
                    batchSize = 0,
                    allowDeepVisualAi = false,
                    pauseReason = "Waiting for device to charge (charging-only mode enabled)"
                )
            }

            if (allowAutoPause) {
                if (thermalRestrictionPreference && resourceState.isThermalThrottling) {
                    return ExecutionPolicy(
                        shouldPauseAnalysis = true,
                        batchSize = 0,
                        allowDeepVisualAi = false,
                        pauseReason = "Analysis paused to prevent device overheating"
                    )
                }

                if (batterySaverPreference && (resourceState.isPowerSaveMode || (!resourceState.isCharging && resourceState.batteryPercentage <= 20))) {
                    return ExecutionPolicy(
                        shouldPauseAnalysis = true,
                        batchSize = 0,
                        allowDeepVisualAi = false,
                        pauseReason = "Battery low (${resourceState.batteryPercentage}%) - analysis paused"
                    )
                }
            }

            val thermalYieldMs = when {
                !allowAutoPause && resourceState.isThermalThrottling -> 125L
                !allowAutoPause && (resourceState.isPowerSaveMode || (!resourceState.isCharging && resourceState.batteryPercentage <= 20)) -> 75L
                thermalRestrictionPreference -> computeThermalYieldDelayMs(
                    isCharging = resourceState.isCharging,
                    isLightThermalWarm = resourceState.isLightThermalWarm
                )
                else -> 0L
            }

            val batchSize: Int
            val allowDeepAi: Boolean

            when {
                resourceState.isLowMemory || resourceState.isThermalThrottling -> {
                    batchSize = 2
                    allowDeepAi = false
                }
                resourceState.isPowerSaveMode || resourceState.batteryPercentage < 25 -> {
                    batchSize = 3
                    allowDeepAi = false
                }
                configuredAnalysisMode.startsWith("Quick", ignoreCase = true) -> {
                    batchSize = 6
                    allowDeepAi = false
                }
                configuredAnalysisMode.startsWith("Deep", ignoreCase = true) -> {
                    batchSize = if (resourceState.isCharging) 8 else 4
                    allowDeepAi = !resourceState.isThermalThrottling
                }
                else -> {
                    batchSize = if (resourceState.isCharging) 8 else 5
                    allowDeepAi = (resourceState.isCharging || resourceState.batteryPercentage > 50) && !resourceState.isThermalThrottling
                }
            }

            return ExecutionPolicy(
                shouldPauseAnalysis = false,
                batchSize = batchSize.coerceIn(2, 8),
                allowDeepVisualAi = allowDeepAi,
                pauseReason = null,
                thermalYieldDelayMs = thermalYieldMs
            )
        }
    }
}
