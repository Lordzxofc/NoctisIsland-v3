package com.lord.noctisisland.features

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandPrefs
import kotlin.math.abs
import kotlin.math.sqrt

class BackTapDetector(
    private val context: Context,
    private val prefs: IslandPrefs,
    private val onTapDetected: (tapCount: Int) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val linearSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelSensor: Sensor? = if (linearSensor == null) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    } else null

    private val handler = Handler(Looper.getMainLooper())
    private var receiverRegistered = false
    private var sensorListening = false

    private val gravity = FloatArray(3)
    private var lastPeakTimeMs = 0L
    private var lastFireTimeMs = 0L
    private var lastMeterUpdateMs = 0L
    private var tapCount = 0

    private val resolveTapRunnable = Runnable {
        val count = tapCount
        tapCount = 0
        if (count == 2) {
            lastFireTimeMs = SystemClock.elapsedRealtime()
            onTapDetected(2)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> updateSensorState()
                Intent.ACTION_SCREEN_OFF -> unregisterSensor()
            }
        }
    }

    fun start() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        updateSensorState()
    }

    fun updateSensorState() {
        val interactive = powerManager?.isInteractive ?: true
        val shouldListen = prefs.masterEnabled && prefs.backTapEnabled && interactive
        if (shouldListen) {
            registerSensor()
        } else {
            unregisterSensor()
        }
    }

    fun stop() {
        unregisterSensor()
        handler.removeCallbacks(resolveTapRunnable)
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(screenReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
    }

    private fun registerSensor() {
        if (sensorListening) return
        val sensor = linearSensor ?: accelSensor ?: return
        val ok = sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME) ?: false
        sensorListening = ok
    }

    private fun unregisterSensor() {
        if (!sensorListening) return
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
        sensorListening = false
        tapCount = 0
        handler.removeCallbacks(resolveTapRunnable)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !prefs.backTapEnabled || !prefs.masterEnabled) return

        val ax: Float
        val ay: Float
        val az: Float

        if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
            ax = event.values[0]
            ay = event.values[1]
            az = event.values[2]
        } else {
            val alpha = 0.8f
            gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
            gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
            gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]
            ax = event.values[0] - gravity[0]
            ay = event.values[1] - gravity[1]
            az = event.values[2] - gravity[2]
        }

        val absZ = abs(az)
        val totalMag = sqrt(ax * ax + ay * ay + az * az)
        val now = SystemClock.elapsedRealtime()

        // Report live peak meter when strong enough (throttled for zero UI lag)
        if (absZ > 0.9f && now - lastMeterUpdateMs > 180L) {
            lastMeterUpdateMs = now
            IslandHub.updateLastTapPeak(absZ)
        }

        val threshold = prefs.backTapThreshold.coerceIn(1.2f, 8.0f)
        if (absZ < threshold) return

        // Suppress lateral shakes: Z must dominate or be strongly above threshold
        val zDominant = totalMag > 0f && (absZ / totalMag) >= 0.58f
        if (!zDominant && absZ < threshold * 1.45f) return

        // Ignore post-fire cooldown and single-tap mechanical ring-down
        if (now - lastFireTimeMs < 800L) return
        if (now - lastPeakTimeMs < 135L) return

        val gap = now - lastPeakTimeMs
        lastPeakTimeMs = now

        if (gap > 520L) {
            tapCount = 1
        } else {
            tapCount += 1
        }

        handler.removeCallbacks(resolveTapRunnable)

        if (tapCount >= 3) {
            tapCount = 0
            lastFireTimeMs = now
            onTapDetected(3)
        } else {
            handler.postDelayed(resolveTapRunnable, 480L)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not needed
    }
}
