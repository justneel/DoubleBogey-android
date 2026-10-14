package com.justneel.golfrangefinder.wear.debug

import android.content.Context

/** The release build's version of the sensor log: it records nothing. */
@Suppress("UNUSED_PARAMETER")
object SensorLog {
    var enabled = false
    fun init(context: Context) = Unit
    fun gyro(timestampMs: Long, x: Double, y: Double, z: Double) = Unit
    fun acceleration(timestampMs: Long, x: Float, y: Float, z: Float) = Unit
    fun location(timestampMs: Long, lat: Double, lon: Double, accuracyMeters: Float) = Unit
    fun heading(timestampMs: Long, degrees: Float) = Unit
    fun event(source: String, message: String) = Unit
    fun onSavedByPhone(name: String) = Unit
}
