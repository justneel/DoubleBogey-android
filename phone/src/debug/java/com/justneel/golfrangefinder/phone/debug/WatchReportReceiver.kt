package com.justneel.golfrangefinder.phone.debug

import android.content.Context
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.datalayer.sendMessage
import com.justneel.golfrangefinder.shared.debug.ReportMeta
import com.justneel.golfrangefinder.shared.debug.WatchReport
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Debug builds only: **Screenshot the watch**. [request] asks the watch for a report (its screenshot and everything it knows, see
 * [WatchReport]), and [onChannelOpened] takes the zip it sends into `files/watch-reports/<id>/`, where [WatchReportStore] keeps it
 * for the computer to pull (`tools/pull_watch_reports.sh`).
 */
object WatchReportReceiver {
    private const val ANSWER_TIMEOUT_MS = 40_000L

    // Not tied to the listener service, which can stop as soon as it has handed over the channel.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<File>>()

    /** Asks the watch for report [id] and returns the folder it was saved to. Throws with a message for the player if the watch doesn't answer. */
    suspend fun request(context: Context, id: String): File {
        val answer = CompletableDeferred<File>()
        pending[id] = answer
        try {
            val sent = runCatching { sendMessage(context, SyncPaths.DEBUG_REPORT_REQUEST, id.toByteArray()) }
            if (sent.isFailure) error("Couldn't reach the watch: ${sent.exceptionOrNull()?.message}")
            if (sent.getOrThrow() == 0) error("No watch is connected.")
            DebugLog.log("Report") { "asked the watch for report $id" }
            return try {
                withTimeout(ANSWER_TIMEOUT_MS) { answer.await() }
            } catch (e: TimeoutCancellationException) {
                error("The watch didn't answer. Make sure the watch app is open and the debug build is installed on both.")
            }
        } finally {
            pending.remove(id)
        }
    }

    fun onChannelOpened(context: Context, channel: ChannelClient.Channel) {
        val (id, bytes) = SyncPaths.decodeReportChannel(channel.path) ?: return
        val app = context.applicationContext
        scope.launch {
            val client = Wearable.getChannelClient(app)
            val saved = runCatching {
                val input = client.getInputStream(channel).await()
                val zip = input.use { it.readBytes() }
                check(zip.size.toLong() == bytes) { "got ${zip.size} of $bytes bytes" }
                unpack(WatchReportStore(app.filesDir), id, zip)
            }
            runCatching { client.close(channel).await() }
            saved.onSuccess { folder ->
                DebugLog.log("Report") { "report $id received from the watch ($bytes bytes)" }
                pending[id]?.complete(folder)
            }.onFailure {
                DebugLog.log("Report") { "report $id from the watch was not kept: ${it.message}" }
                pending[id]?.completeExceptionally(IllegalStateException("The report from the watch was cut off. Try again."))
            }
        }
    }

    /** Writes the zip's files into the report's folder, and the note file that says what was in it. */
    private fun unpack(store: WatchReportStore, id: String, zip: ByteArray): File {
        val folder = store.folder(id)
        folder.deleteRecursively()
        folder.mkdirs()
        val root = folder.canonicalFile
        ZipInputStream(zip.inputStream()).use { input ->
            generateSequence { input.nextEntry }.forEach { entry ->
                val target = File(root, entry.name).canonicalFile
                // A name that climbs out of the folder isn't one the watch writes.
                if (!entry.isDirectory && target.path.startsWith(root.path + File.separator)) {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { input.copyTo(it) }
                }
            }
        }
        val report = WatchReport.fromJson(File(folder, WatchReport.FILE).readText())
        store.writeMeta(ReportMeta(id = id, takenAtMs = report.takenAtMs, hasScreenshot = report.screenshot != null))
        return folder
    }
}
