package com.maphack.doublebogey.wear.debug

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.maphack.doublebogey.shared.sync.SyncPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File

/**
 * Sends the watch's debug log to the phone, all the time, so a problem on the course can be looked at later without connecting the
 * watch to a computer. Every line [DebugLog] writes also goes to a segment in `files/debug-log-spool/` ([SensorLogSpool]). A segment
 * is closed every [CLOSE_EVERY_MS] and sent over a Data Layer channel ([SyncPaths.watchLogChannel]) as soon as the phone is in reach.
 * The phone keeps it in `files/watch-debug.log`. It answers once the segment is on disk, and only then does [onSavedByPhone] delete
 * the watch's copy, so a segment sent while the phone was away waits and goes later. Debug builds only; this is not a setting.
 * The stream's own lines (source [SOURCE]) are not streamed, or sending a segment would make the next one.
 */
object WatchLogStream {
    /** What the stream's own log lines are called. */
    const val SOURCE = "Log stream"

    private const val FLUSH_EVERY_MS = 2_000L
    private const val CLOSE_EVERY_MS = 60_000L
    private const val UPLOAD_EVERY_MS = 30_000L
    private const val RESEND_AFTER_MS = 5 * 60_000L
    private const val MAX_SEGMENT_BYTES = 200_000L

    private val lock = Any()
    private val buffer = StringBuilder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var spool: SensorLogSpool? = null
    private var appContext: Context? = null
    private val sentAtMs = mutableMapOf<String, Long>()

    fun init(context: Context) {
        appContext = context.applicationContext
        spool = SensorLogSpool(File(context.applicationContext.filesDir, "debug-log-spool"), MAX_SEGMENT_BYTES)
        scope.launch {
            var sinceClose = 0L
            while (true) {
                delay(FLUSH_EVERY_MS)
                flush()
                sinceClose += FLUSH_EVERY_MS
                if (sinceClose >= CLOSE_EVERY_MS) {
                    sinceClose = 0L
                    spool?.close()
                }
            }
        }
        scope.launch {
            while (true) {
                runCatching { upload() }
                delay(UPLOAD_EVERY_MS)
            }
        }
    }

    /** A line of the debug log, as it was written to the watch's own log. */
    fun add(source: String, line: String) {
        if (source == SOURCE) return
        synchronized(lock) { buffer.append(line).append('\n') }
    }

    /** The phone has written the segment [name] to its copy, so the watch's can go. */
    fun onSavedByPhone(name: String) {
        scope.launch {
            sentAtMs.remove(name)
            spool?.delete(name)
        }
    }

    private fun flush() {
        val text = synchronized(lock) { buffer.toString().also { buffer.setLength(0) } }
        if (text.isNotEmpty()) runCatching { spool?.append(text) }
    }

    private suspend fun upload() {
        val ctx = appContext ?: return
        val now = System.currentTimeMillis()
        val waiting = spool?.closed().orEmpty().filter { now - (sentAtMs[it.name] ?: 0L) >= RESEND_AFTER_MS }
        if (waiting.isEmpty()) return
        val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
        val phone = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return
        val channels = Wearable.getChannelClient(ctx)
        for (segment in waiting) {
            val sent = runCatching {
                val channel = channels.openChannel(phone.id, SyncPaths.watchLogChannel(segment.name, segment.length())).await()
                try {
                    channels.getOutputStream(channel).await().use { out -> segment.inputStream().use { it.copyTo(out) } }
                } finally {
                    runCatching { channels.close(channel).await() }
                }
            }
            if (sent.isFailure) {
                DebugLog.log(SOURCE) { "couldn't send ${segment.name} to the phone: ${sent.exceptionOrNull()?.message}" }
                return
            }
            sentAtMs[segment.name] = System.currentTimeMillis()
        }
    }
}
