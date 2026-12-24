package com.wavetext.airledbanner.projection

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.Surface
import com.wavetext.airledbanner.core.WaveDetector

/** Feeds acceleration along the display's horizontal axis to [detector] on a dedicated thread. */
class MotionSource(context: Context, private val detector: WaveDetector) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val linear: Sensor? = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val sensor: Sensor? = linear ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val highPass = if (linear == null) HighPass() else null
    private var thread: HandlerThread? = null

    val isAvailable: Boolean get() = sensor != null

    /** One of the `Surface.ROTATION_*` values. */
    @Volatile var rotation: Int = Surface.ROTATION_0

    fun start() {
        if (thread != null || sensor == null) return
        val t = HandlerThread("wave-sensor", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
        thread = t
        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST, Handler(t.looper))
    }

    fun stop() {
        manager.unregisterListener(this)
        thread?.quitSafely()
        thread = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val raw = when (rotation) {
            Surface.ROTATION_90 -> -event.values[1]
            Surface.ROTATION_180 -> -event.values[0]
            Surface.ROTATION_270 -> event.values[1]
            else -> event.values[0]
        }
        val acceleration = highPass?.filter(event.timestamp, raw) ?: raw
        // Sensor time counts deep sleep, frame time does not: convert to frame time.
        val clockOffset = SystemClock.elapsedRealtimeNanos() - System.nanoTime()
        detector.onSample(event.timestamp - clockOffset, acceleration)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}

/** Removes gravity from raw accelerometer data by subtracting its slow-moving average. */
class HighPass {
    private var average = 0f
    private var lastNanos = 0L

    fun filter(nanos: Long, value: Float): Float {
        val dt = (nanos - lastNanos) / 1e9f
        val restart = lastNanos == 0L || dt !in 0f..0.2f
        lastNanos = nanos
        average = if (restart) value else average + (value - average) * dt / (SECONDS + dt)
        return value - average
    }

    private companion object {
        /** Long against a 0.3 s swing, short against re-aiming the phone. */
        const val SECONDS = 0.6f
    }
}
