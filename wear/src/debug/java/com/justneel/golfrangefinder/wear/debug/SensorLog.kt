package com.justneel.golfrangefinder.wear.debug

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Locale

/**
 * Every sensor reading the watch takes, and what the app did, for analysis later. Debug builds only, and only while the phone's
 * **Record all sensor data** setting is on.
 *
 * The watch has little room, so the phone keeps the log (`files/sensor-log.jsonl` on the phone, which only ever grows). The
 * watch writes to segments in `files/sensor-log/` ([SensorLogSpool]) and streams each finished segment to the phone over a Data
 * Layer channel. The phone answers once it has written the segment to disk, and only then does [onSavedByPhone] delete the
 * watch's copy. With the phone out of reach, the segments wait on the watch, and go when it is back. Turning the setting off and on
 * again, or restarting the app, loses nothing. Each line is a JSON array that starts with a kind and the time in milliseconds
 * since 1970:
 * - `["g", t, x, y, z]`: gyroscope, in deg/s about each axis
 * - `["a", t, x, y, z]`: acceleration with gravity removed, in m/s2
 * - `["l", t, lat, lon, accuracyMeters]`: a GPS fix, with the time of the fix
 * - `["h", t, degrees]`: the compass heading, when the app is reading it
 * - `["e", t, source, message]`: a line of the debug log, such as a swing detected, ignored, or confirmed
 * - `["m", t, text]`: recording started or stopped. The phone adds `["m", t, "segment", name]` before each segment.
 *
 * Read the phone's copy with `adb shell run-as com.justneel.golfrangefinder cat files/sensor-log.jsonl`. At 100 readings a second
 * from each of two sensors it grows by about 30 MB an hour. Lines reach the spool every couple of seconds, so a crash loses the last few.
 * When the watch has under [MIN_FREE_BYTES] left, it stops adding lines until the phone has taken some.
 */
object SensorLog {
    private const val FLUSH_EVERY_MS = 2_000L
    private const val UPLOAD_EVERY_MS = 30_000L

    /** A segment sent without an answer is sent again after this long. */
    private const val RESEND_AFTER_MS = 5 * 60_000L

    /** Below this much free space on the watch, nothing more is recorded until the phone has taken some. */
    const val MIN_FREE_BYTES = 150_000_000L

    private val lock = Any()
    private val buffer = StringBuilder()
    private val fileLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var spool: SensorLogSpool? = null
    private var appContext: Context? = null
    private var on = false
    private var full = false
    private val sentAtMs = mutableMapOf<String, Long>()

    /** Set from the phone's **Record all sensor data** setting. While it's off, nothing is added. */
    var enabled: Boolean
        get() = synchronized(lock) { on }
        set(value) {
            synchronized(lock) {
                if (value == on) return
                if (value) {
                    on = true
                    append("[\"m\",${System.currentTimeMillis()},\"recording on\"]")
                } else {
                    append("[\"m\",${System.currentTimeMillis()},\"recording off\"]")
                    on = false
                }
            }
            if (!value) flush()
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        spool = SensorLogSpool(File(context.applicationContext.filesDir, "sensor-log"))
        scope.launch {
            while (true) {
                delay(FLUSH_EVERY_MS)
                flush()
            }
        }
        scope.launch {
            while (true) {
                runCatching { uploadFinishedSegments() }
                delay(UPLOAD_EVERY_MS)
            }
        }
    }

    /** The phone has written the segment [name] to its log, so the watch's copy can go. */
    fun onSavedByPhone(name: String) {
        scope.launch {
            sentAtMs.remove(name)
            if (spool?.delete(name) == true) DebugLog.log("Sensor log") { "the phone has $name: deleted it from the watch" }
        }
    }

    /** Sends each finished segment to the phone that isn't already on its way. */
    private suspend fun uploadFinishedSegments() {
        val ctx = appContext ?: return
        val now = System.currentTimeMillis()
        val waiting = spool?.closed().orEmpty().filter { now - (sentAtMs[it.name] ?: 0L) >= RESEND_AFTER_MS }
        if (waiting.isEmpty()) return
        val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
        val phone = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return
        val channels = Wearable.getChannelClient(ctx)
        for (segment in waiting) {
            val sent = runCatching {
                val channel = channels.openChannel(phone.id, SyncPaths.sensorLogChannel(segment.name, segment.length())).await()
                try {
                    channels.getOutputStream(channel).await().use { out -> segment.inputStream().use { it.copyTo(out) } }
                } finally {
                    runCatching { channels.close(channel).await() }
                }
            }
            if (sent.isFailure) {
                DebugLog.log("Sensor log") { "couldn't send ${segment.name} to the phone: ${sent.exceptionOrNull()?.message}" }
                return
            }
            sentAtMs[segment.name] = System.currentTimeMillis()
            DebugLog.log("Sensor log") { "sent ${segment.name} (${segment.length()} bytes) to the phone" }
        }
    }

    fun gyro(timestampMs: Long, x: Double, y: Double, z: Double) = line("g", timestampMs, x, y, z)

    fun acceleration(timestampMs: Long, x: Float, y: Float, z: Float) = line("a", timestampMs, x.toDouble(), y.toDouble(), z.toDouble())

    fun location(timestampMs: Long, lat: Double, lon: Double, accuracyMeters: Float) {
        if (!enabled) return
        synchronized(lock) {
            if (on) append(String.format(Locale.US, "[\"l\",%d,%.7f,%.7f,%.1f]", timestampMs, lat, lon, accuracyMeters))
        }
    }

    fun heading(timestampMs: Long, degrees: Float) {
        if (!enabled) return
        synchronized(lock) {
            if (on) append(String.format(Locale.US, "[\"h\",%d,%.1f]", timestampMs, degrees))
        }
    }

    /** A line of the debug log. Called for every one of them, and only does anything while recording. */
    fun event(source: String, message: String) {
        synchronized(lock) {
            if (on) append("[\"e\",${System.currentTimeMillis()},${quote(source)},${quote(message)}]")
        }
    }

    private fun line(kind: String, timestampMs: Long, x: Double, y: Double, z: Double) {
        synchronized(lock) {
            if (on) append(String.format(Locale.US, "[\"%s\",%d,%.2f,%.2f,%.2f]", kind, timestampMs, x, y, z))
        }
    }

    private fun append(line: String) {
        buffer.append(line).append('\n')
    }

    private fun quote(text: String) = buildString {
        append('"')
        text.forEach {
            when {
                it == '"' -> append("\\\"")
                it == '\\' -> append("\\\\")
                it == '\n' -> append("\\n")
                it < ' ' -> append(' ')
                else -> append(it)
            }
        }
        append('"')
    }

    /** Writes what has been collected to the open segment. Once recording is off, it closes the segment so it can be sent. */
    private fun flush() {
        scope.launch {
            fileLock.withLock {
                val text = synchronized(lock) { buffer.toString().also { buffer.setLength(0) } to on }
                val (lines, recording) = text
                val target = spool ?: return@withLock
                if (lines.isNotEmpty()) {
                    // A watch that is nearly out of room has to wait for the phone to take segments.
                    val room = target.freeBytes() > MIN_FREE_BYTES
                    if (room) runCatching { target.append(lines) }
                    if (room == full) {
                        full = !room
                        DebugLog.log("Sensor log") { if (full) "the watch is nearly full: not recording until the phone has taken some" else "recording again" }
                    }
                }
                if (!recording) target.close()
            }
        }
    }
}
