package com.nik.spark.device

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Detects two strong shakes within ~1.2 s. */
class ShakeDetector(private val onDoubleShake: () -> Unit) : SensorEventListener {
    private var lastPeak = 0L
    private var firstShake = 0L
    private var lastTrigger = 0L

    fun start(c: Context) {
        val sm = c.getSystemService(SensorManager::class.java) ?: return
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop(c: Context) { c.getSystemService(SensorManager::class.java)?.unregisterListener(this) }

    override fun onSensorChanged(e: SensorEvent) {
        val x = e.values[0]; val y = e.values[1]; val z = e.values[2]
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (g < 2.7f) return
        val now = System.currentTimeMillis()
        if (now - lastPeak < 300) { lastPeak = now; return }   // same shake still going
        lastPeak = now
        if (firstShake != 0L && now - firstShake < 1200 && now - lastTrigger > 2000) {
            firstShake = 0L
            lastTrigger = now
            onDoubleShake()
        } else {
            firstShake = now
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
