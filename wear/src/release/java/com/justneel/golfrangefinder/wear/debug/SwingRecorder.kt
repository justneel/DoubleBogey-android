package com.justneel.golfrangefinder.wear.debug

import android.content.Context

/** The release build's version of the swing recorder: it keeps and sends nothing. */
@Suppress("UNUSED_PARAMETER")
object SwingRecorder {
    var enabled = false
    fun init(context: Context) = Unit
    fun onAcceleration(magnitude: Double) = Unit
    fun onGyro(timestampMs: Long, gx: Double, gy: Double, gz: Double) = Unit
    fun onBurst(timestampMs: Long, peak: Double, durationMs: Long, reversals: Int, accel: Double, accepted: Boolean) = Unit
    fun label(kind: String, swingAtMs: Long? = null) = Unit
}
