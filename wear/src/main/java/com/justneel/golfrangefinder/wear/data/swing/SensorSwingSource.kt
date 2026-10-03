package com.justneel.golfrangefinder.wear.data.swing

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.justneel.golfrangefinder.shared.swing.MotionSample
import com.justneel.golfrangefinder.shared.swing.SwingDetector
import com.justneel.golfrangefinder.shared.swing.SwingEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import kotlin.math.sqrt

/**
 * Reads the watch's gyroscope and runs it through a [SwingDetector].
 * The sensor only runs while something collects the flow, which saves battery between rounds.
 */
class SensorSwingSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : SwingSource {

    override fun swings(): Flow<SwingEvent> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyroscope == null) {
            close()
            return@callbackFlow
        }
        val detector = SwingDetector()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val magnitudeRadPerSec = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2],
                )
                // Sensor timestamps count from boot. Convert to wall-clock time.
                val ageMs = (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
                val sample = MotionSample(
                    timestampMs = System.currentTimeMillis() - ageMs,
                    rotationDegPerSec = Math.toDegrees(magnitudeRadPerSec.toDouble()),
                )
                detector.onSample(sample)?.let { trySend(it) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, gyroscope, SAMPLING_PERIOD_US)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    private companion object {
        /** 100 readings per second. A swing lasts about a second, so this resolves the peak well. */
        const val SAMPLING_PERIOD_US = 10_000
    }
}
