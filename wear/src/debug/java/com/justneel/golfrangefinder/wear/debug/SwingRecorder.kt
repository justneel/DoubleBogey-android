package com.justneel.golfrangefinder.wear.debug

import android.content.Context
import com.justneel.golfrangefinder.datalayer.sendMessage
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.ArrayDeque

/**
 * Keeps the watch's last minute or so of motion, so a swing detector can be tuned from real data. Debug builds only.
 *
 * The player's own actions say what happened, so each is a label:
 * - `confirmed`: the detector found a swing and the player picked a club for it.
 * - `false_positive`: the detector found a swing and the player said it wasn't a shot.
 * - `missed`: the player added a shot by hand, so a swing happened that the detector didn't report.
 * - `background`: every few minutes, a stretch of ordinary motion (walking, a hand on the club), for contrast.
 *
 * Each label writes one JSON line with the readings and the bursts the detector saw. The line is appended to
 * `files/swing-data.jsonl` on the watch and sent to the phone, which keeps its own copy. Times are milliseconds
 * before the label. A sample is `[ms, gyroX, gyroY, gyroZ (deg/s), acceleration (m/s2)]`, 20 per second, and a burst is
 * `[ms, peak deg/s, duration ms, direction changes, acceleration, counted as a swing]`.
 */
object SwingRecorder {
    private const val BIN_MS = 50L
    private const val KEEP_MS = 90_000L
    private const val BACKGROUND_EVERY_MS = 4 * 60_000L
    private const val BACKGROUND_WINDOW_MS = 20_000L
    private const val MISSED_WINDOW_MS = 60_000L
    private const val BEFORE_SWING_MS = 12_000L
    private const val MAX_FILE_BYTES = 5_000_000L

    private class Sample(val t: Long, val gx: Double, val gy: Double, val gz: Double, val accel: Double)
    private class Burst(val t: Long, val peak: Double, val durationMs: Long, val reversals: Int, val accel: Double, val accepted: Boolean)

    private val samples = ArrayDeque<Sample>()
    private val bursts = ArrayDeque<Burst>()
    private var context: Context? = null
    private var lastAccel = 0.0
    private var binStart = 0L
    private var binBest: Sample? = null
    private var lastBackgroundMs = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Set from the phone's **Record swing data** setting. While it's off, nothing is kept or sent. */
    @Volatile
    var enabled = false

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /** One acceleration reading, in m/s2, with gravity removed. */
    @Synchronized
    fun onAcceleration(magnitude: Double) {
        if (!enabled) return
        lastAccel = magnitude
    }

    /** One gyroscope reading, in deg/s per axis. Keeps the fastest reading of every 50 ms. */
    @Synchronized
    fun onGyro(timestampMs: Long, gx: Double, gy: Double, gz: Double) {
        if (!enabled) return
        if (lastBackgroundMs == 0L) lastBackgroundMs = timestampMs
        val sample = Sample(timestampMs, gx, gy, gz, lastAccel)
        if (timestampMs - binStart >= BIN_MS) {
            binBest?.let { samples.addLast(it) }
            binBest = sample
            binStart = timestampMs
            while (samples.isNotEmpty() && timestampMs - samples.first.t > KEEP_MS) samples.removeFirst()
            while (bursts.isNotEmpty() && timestampMs - bursts.first.t > KEEP_MS) bursts.removeFirst()
        } else if (binBest == null || speed(sample) > speed(binBest!!)) {
            binBest = sample
        }
        if (timestampMs - lastBackgroundMs >= BACKGROUND_EVERY_MS) {
            lastBackgroundMs = timestampMs
            record("background", timestampMs - BACKGROUND_WINDOW_MS, swingAtMs = null)
        }
    }

    /** A burst the detector finished, whether or not it counted as a swing. */
    @Synchronized
    fun onBurst(timestampMs: Long, peak: Double, durationMs: Long, reversals: Int, accel: Double, accepted: Boolean) {
        if (!enabled) return
        bursts.addLast(Burst(timestampMs, peak, durationMs, reversals, accel, accepted))
    }

    /** Saves the motion around now under [kind]. [swingAtMs] is when the detector reported the swing, if there was one. */
    @Synchronized
    fun label(kind: String, swingAtMs: Long? = null) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        val from = when {
            swingAtMs != null -> maxOf(swingAtMs - BEFORE_SWING_MS, now - KEEP_MS)
            else -> now - MISSED_WINDOW_MS
        }
        lastBackgroundMs = now
        record(kind, from, swingAtMs)
    }

    private fun record(kind: String, fromMs: Long, swingAtMs: Long?) {
        val now = System.currentTimeMillis()
        val picked = samples.filter { it.t >= fromMs }
        val inWindow = bursts.filter { it.t >= fromMs }
        val json = buildString {
            append("{\"kind\":\"").append(kind).append("\",\"at\":").append(now)
            if (swingAtMs != null) append(",\"swingMsBefore\":").append(now - swingAtMs)
            append(",\"samples\":[")
            picked.forEachIndexed { i, s ->
                if (i > 0) append(',')
                append('[').append(s.t - now).append(',').append(s.gx.toInt()).append(',').append(s.gy.toInt()).append(',')
                    .append(s.gz.toInt()).append(',').append("%.1f".format(java.util.Locale.US, s.accel)).append(']')
            }
            append("],\"bursts\":[")
            inWindow.forEachIndexed { i, b ->
                if (i > 0) append(',')
                append('[').append(b.t - now).append(',').append(b.peak.toInt()).append(',').append(b.durationMs).append(',')
                    .append(b.reversals).append(',').append("%.1f".format(java.util.Locale.US, b.accel)).append(',').append(b.accepted).append(']')
            }
            append("]}")
        }
        DebugLog.log("Swing data") { "saved '$kind' with ${picked.size} readings and ${inWindow.size} bursts" }
        val ctx = context ?: return
        scope.launch {
            runCatching {
                val file = File(ctx.filesDir, "swing-data.jsonl")
                if (file.exists() && file.length() > MAX_FILE_BYTES) file.renameTo(File(ctx.filesDir, "swing-data.jsonl.1"))
                file.appendText(json + "\n")
            }
            runCatching { sendMessage(ctx, SyncPaths.DEBUG_SWING_DATA, json.toByteArray()) }
                .onFailure { DebugLog.log("Swing data") { "not sent to the phone: ${it.message}" } }
        }
    }

    private fun speed(s: Sample) = Math.abs(s.gx) + Math.abs(s.gy) + Math.abs(s.gz)
}
