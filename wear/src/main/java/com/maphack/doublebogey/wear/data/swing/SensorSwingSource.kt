package com.maphack.doublebogey.wear.data.swing

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.SwingRecorder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

/**
 * Reads the watch's gyroscope and runs it through a [SwingDetector].
 * The sensor only runs while something collects the flow, which saves battery between rounds, and delivers its readings in
 * batches of up to a second.
 */
class SensorSwingSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: WatchSettingsRepository,
) : SwingSource {

    override fun swings(): Flow<SwingEvent> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyroscope == null) {
            close()
            return@callbackFlow
        }
        val recentAccel = ArrayDeque<DoubleArray>()
        val detector = SwingDetector(onBurst = { peak, durationMs, reversals, accepted ->
            if (BuildConfig.DEBUG) {
                val now = System.currentTimeMillis()
                val accel = recentAccel.filter { it[0] >= now - durationMs - 200 }.maxOfOrNull { it[1] } ?: 0.0
                SwingRecorder.onBurst(now, peak, durationMs, reversals, accel, accepted)
                DebugLog.log("Swing") {
                    "burst peak=${peak.toInt()} deg/s, $durationMs ms, reversals $reversals, " +
                        "accel ${"%.1f".format(accel)} m/s2 -> ${if (accepted) "SWING" else "ignored"}"
                }
            }
        })
        // Debug builds tune the detector from the phone while the round runs, so changing the sensitivity doesn't restart the sensor.
        if (BuildConfig.DEBUG) {
            launch {
                settingsRepository.settings.map { it.swingSensitivity to it.tuning }.distinctUntilChanged().collect { (sensitivity, tuning) ->
                    val cooldownMs = tuning.swingCooldownMs
                    detector.peakThresholdDegPerSec = SwingDetector.peakThresholdFor(sensitivity)
                    detector.refractoryMs = cooldownMs
                    detector.minDurationMs = tuning.swingMinMs.toLong()
                    detector.maxDurationMs = tuning.swingMaxMs.toLong()
                    detector.endQuietMs = tuning.swingEndQuietMs.toLong()
                    DebugLog.log("Swing") { "sensitivity $sensitivity: a swing needs ${detector.peakThresholdDegPerSec.toInt()} deg/s, lasting ${detector.minDurationMs}-${detector.maxDurationMs} ms, ended by ${detector.endQuietMs} ms of calm, then $cooldownMs ms of quiet" }
                }
            }
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                    val a = sqrt(event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2])
                    if (BuildConfig.DEBUG) {
                        val ageMs = (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
                        SensorLog.acceleration(System.currentTimeMillis() - ageMs, event.values[0], event.values[1], event.values[2])
                        SwingRecorder.onAcceleration(a.toDouble())
                        recentAccel.addLast(doubleArrayOf((System.currentTimeMillis() - ageMs).toDouble(), a.toDouble()))
                        while (recentAccel.size > 400) recentAccel.removeFirst()
                    }
                    return
                }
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
                    axesDegPerSec = DoubleArray(3) { Math.toDegrees(event.values[it].toDouble()) },
                )
                if (BuildConfig.DEBUG) SensorLog.gyro(sample.timestampMs, sample.axesDegPerSec[0], sample.axesDegPerSec[1], sample.axesDegPerSec[2])
                if (BuildConfig.DEBUG) SwingRecorder.onGyro(sample.timestampMs, sample.axesDegPerSec[0], sample.axesDegPerSec[1], sample.axesDegPerSec[2])
                detector.onSample(sample)?.let { trySend(it) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, gyroscope, SAMPLING_PERIOD_US, MAX_REPORT_LATENCY_US)
        // Registered whenever this is a debug build: the Record swing data setting arrives after the sensors start.
        if (BuildConfig.DEBUG) {
            sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)?.let { sensorManager.registerListener(listener, it, SAMPLING_PERIOD_US, MAX_REPORT_LATENCY_US) }
        }
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    private companion object {
        /** 100 readings per second. A swing lasts about a second, so this resolves the peak well. */
        const val SAMPLING_PERIOD_US = 10_000

        /**
         * The sensor hardware holds readings for up to this long and hands them over together, so the processor sleeps
         * between batches. A swing is found up to a second late. Readings keep the time they were taken, so where the player
         * stood for it doesn't change.
         */
        const val MAX_REPORT_LATENCY_US = 1_000_000
    }
}
