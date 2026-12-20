package com.example.photo.util

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.sqrt

/**
 * Pure JVM-testable shake threshold & debounce calculator.
 */
object ShakePhysics {
    const val SHAKE_G_FORCE_THRESHOLD = 2.35f
    const val SHAKE_DEBOUNCE_MS = 1200L

    fun computeNormalizedGForce(
        ax: Float,
        ay: Float,
        az: Float,
        gravityEarth: Float = SensorManager.GRAVITY_EARTH
    ): Float {
        val g = gravityEarth.coerceAtLeast(0.01f)
        val gX = ax / g
        val gY = ay / g
        val gZ = az / g
        return sqrt(gX * gX + gY * gY + gZ * gZ)
    }

    fun shouldTriggerShake(
        gForce: Float,
        nowMs: Long,
        lastTriggerMs: Long,
        threshold: Float = SHAKE_G_FORCE_THRESHOLD,
        debounceMs: Long = SHAKE_DEBOUNCE_MS
    ): Boolean {
        if (gForce < threshold) return false
        return lastTriggerMs <= 0L || (nowMs - lastTriggerMs) >= debounceMs
    }
}

/**
 * Lifecycle-aware hardware accelerometer shake detector.
 * Registers `Sensor.TYPE_ACCELEROMETER` strictly while `enabled == true` AND the host Lifecycle
 * is `ON_RESUME`, automatically unregistering on `ON_PAUSE` or `onDispose` for zero idle battery drain.
 */
@Composable
fun rememberShakeListener(
    enabled: Boolean,
    onShake: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnShake by rememberUpdatedState(onShake)

    DisposableEffect(enabled, lifecycleOwner, context) {
        if (!enabled) {
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            return@DisposableEffect onDispose {}
        }

        var isRegistered = false
        var lastShakeTimestampMs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
                val gForce = ShakePhysics.computeNormalizedGForce(
                    ax = event.values[0],
                    ay = event.values[1],
                    az = event.values[2]
                )
                val now = System.currentTimeMillis()
                if (ShakePhysics.shouldTriggerShake(gForce, now, lastShakeTimestampMs)) {
                    lastShakeTimestampMs = now
                    latestOnShake()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun registerSensor() {
            if (!isRegistered) {
                isRegistered = sensorManager.registerListener(
                    listener,
                    accelerometer,
                    SensorManager.SENSOR_DELAY_UI
                )
            }
        }

        fun unregisterSensor() {
            if (isRegistered) {
                sensorManager.unregisterListener(listener)
                isRegistered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            registerSensor()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> registerSensor()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> unregisterSensor()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterSensor()
        }
    }
}
