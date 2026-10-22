package com.maphack.doublebogey.wear.data.heading

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.maphack.doublebogey.shared.geo.DeviceHeading
import com.maphack.doublebogey.shared.geo.HeadingSmoother
import com.maphack.doublebogey.wear.debug.SensorLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import kotlin.math.roundToInt

/** Reads the compass heading from the rotation vector sensor, the way the watch points when flat and the way the player looks when it is raised ([DeviceHeading]). */
class SensorHeadingSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : HeadingSource {

    override fun headingDegrees(): Flow<Float> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotation == null) {
            close()
            return@callbackFlow
        }
        val matrix = FloatArray(9)
        val smoother = HeadingSmoother()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                val raw = DeviceHeading.degrees(DoubleArray(9) { matrix[it].toDouble() })
                SensorLog.heading(System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000, raw.toFloat())
                // Rounding to whole degrees keeps the arrow from redrawing on sensor noise.
                trySend(smoother.add(raw).roundToInt().toFloat() % 360f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }.distinctUntilChanged()
}
