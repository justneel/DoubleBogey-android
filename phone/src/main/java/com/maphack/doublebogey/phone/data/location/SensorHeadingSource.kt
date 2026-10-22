package com.maphack.doublebogey.phone.data.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.maphack.doublebogey.shared.geo.HeadingSmoother
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Reads the compass heading from the rotation vector sensor. The phone is held upright, like a navigation app, so the
 * heading is where the back of the phone points, not where the top edge does.
 */
class SensorHeadingSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : HeadingSource {

    override fun headings(): Flow<CompassHeading> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotation == null) {
            close()
            return@callbackFlow
        }
        val matrix = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val smoother = HeadingSmoother()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                // Held upright, the camera looks along the phone's -Z axis. Flat on a table, the top edge is the direction.
                val upright = kotlin.math.abs(matrix[7]) > 0.5f
                if (upright) {
                    SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                } else {
                    matrix.copyInto(remapped)
                }
                SensorManager.getOrientation(remapped, orientation)
                val degrees = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f
                // Smoothed, and in whole degrees, so the cone doesn't shake on sensor noise.
                trySend(CompassHeading(smoother.add(degrees.toDouble()).roundToInt().toFloat() % 360f, magnetic = true))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }.distinctUntilChanged()
}
