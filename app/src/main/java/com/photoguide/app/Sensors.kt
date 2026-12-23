package com.photoguide.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What the phone's motion sensors say.
 * tilt: degrees away from straight (portrait or landscape), signed.
 * flatness: degrees away from lying flat (0 = flat, good for top-down food).
 * pitch: degrees the phone leans forward or back from upright.
 * shake: how much the phone is moving (rad/s, smoothed).
 * gx, gy: gravity on the screen plane, -1..1, for the food bubble.
 */
data class MotionInfo(
    val tilt: Float = 0f,
    val flatness: Float = 90f,
    val pitch: Float = 0f,
    val shake: Float = 0f,
    val gx: Float = 0f,
    val gy: Float = 0f,
)

class MotionSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyro: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _state = MutableStateFlow(MotionInfo())
    val state: StateFlow<MotionInfo> = _state

    private val g = FloatArray(3)
    private var shake = 0f

    fun start() {
        gravitySensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        gyro?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        manager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val a = 0.25f
                for (i in 0..2) g[i] = g[i] + a * (event.values[i] - g[i])
                publish()
            }
            Sensor.TYPE_GYROSCOPE -> {
                val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
                val mag = sqrt(x * x + y * y + z * z)
                shake = shake + 0.2f * (mag - shake)
            }
        }
    }

    private fun publish() {
        val (x, y, z) = Triple(g[0], g[1], g[2])
        val norm = sqrt(x * x + y * y + z * z).coerceAtLeast(0.001f)
        val roll = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        val tilt = roll - 90f * (roll / 90f).roundToInt()
        val flatness = Math.toDegrees(acos((abs(z) / norm).toDouble().coerceIn(0.0, 1.0))).toFloat()
        val pitch = Math.toDegrees(asin((z / norm).toDouble().coerceIn(-1.0, 1.0))).toFloat()
        _state.value = MotionInfo(
            tilt = tilt,
            flatness = flatness,
            pitch = pitch,
            shake = shake,
            gx = (x / norm),
            gy = (y / norm),
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
