package com.aum.nothingioslauncher

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Hardware Back Tap detector (iOS Accessibility Back Tap):
 * Uses linear accelerometer Z-axis sharp impulses to detect a crisp double-tap
 * on the back of the phone while filtering out normal walking/hand motion.
 */
class BackTapDetector(
    private val context: Context,
    private val onDoubleBackTap: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var running = false
    private var lastPeakMs = 0L
    private var lastTriggerMs = 0L
    private var tapCount = 0

    fun start() {
        if (running) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        running = true
    }

    fun stop() {
        if (!running) return
        sensorManager.unregisterListener(this)
        running = false
        tapCount = 0
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_LINEAR_ACCELERATION) return
        val ax = abs(event.values[0])
        val ay = abs(event.values[1])
        val az = abs(event.values[2])

        // Crisp Z-axis impulse (back of phone tap) dominating X/Y movement
        if (az > 5.8f && az > (ax + ay) * 1.25f) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMs < 1100L) return
            val delta = now - lastPeakMs
            if (delta in 110L..420L) {
                tapCount++
                lastPeakMs = now
                if (tapCount >= 2) {
                    tapCount = 0
                    lastTriggerMs = now
                    HardwareAccelerator.Taptic.success(context)
                    onDoubleBackTap()
                }
            } else if (delta > 420L) {
                tapCount = 1
                lastPeakMs = now
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
