package com.maphack.doublebogey.wear.debug

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * A log for finding out what the app and the other device did, kept in debug builds only. Each line goes to Logcat
 * under the tag [TAG], to a ring buffer the debug screen shows, and to `files/debug.log`, which stays across runs.
 *
 * Each line also goes to the phone ([WatchLogStream]), which keeps it in `files/watch-debug.log`.
 *
 * Read it from a computer with `adb logcat -s GolfDebug`, or `adb shell run-as com.maphack.doublebogey cat files/debug.log`.
 * Release builds have an empty version of this object, so nothing is kept and no message is even built.
 */
object DebugLog {
    const val TAG = "GolfDebug"
    private const val MAX_LINES = 400
    private const val MAX_FILE_BYTES = 200_000L

    private val lines = ArrayDeque<String>()
    private var file: File? = null
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    /** Opens the log file. Call it once, when the app starts. */
    fun init(context: Context) {
        file = File(context.filesDir, "debug.log").also {
            // Start a new file when the old one gets big, keeping the last run's lines in debug.log.1.
            if (it.exists() && it.length() > MAX_FILE_BYTES) it.renameTo(File(context.filesDir, "debug.log.1"))
        }
        log("App") { "started (pid ${android.os.Process.myPid()})" }
    }

    /** Adds a line. [message] is only called in debug builds. */
    inline fun log(source: String, message: () -> String) = add(source, message())

    @PublishedApi
    internal fun add(source: String, message: String) {
        val line = "${time.format(Date())} [$source] $message"
        runCatching { Log.d(TAG, line) }
        synchronized(lines) {
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        runCatching { file?.appendText(line + "\n") }
        SensorLog.event(source, message)
        WatchLogStream.add(source, line)
    }

    /** The lines kept in memory, newest first. */
    fun entries(): List<String> = synchronized(lines) { lines.toList().asReversed() }

    fun clear() {
        synchronized(lines) { lines.clear() }
        runCatching { file?.writeText("") }
    }
}
