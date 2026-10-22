package com.maphack.doublebogey.phone.debug

import android.content.Context
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.maphack.doublebogey.datalayer.sendMessage
import com.maphack.doublebogey.shared.debug.ReportMeta
import com.maphack.doublebogey.shared.debug.WatchReport
import com.maphack.doublebogey.shared.sync.SyncPaths
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
import javax.inject.Inject

/** The picture the watch sent ahead of its report: a PNG in the cache, or the reason there isn't one. */
data class EarlyShot(val png: File?, val problem: String?)

/** A report that was asked for. The screenshot comes first, then the rest, and each can fail on its own. */
interface ReportRequest {
    /** The screenshot, as soon as the watch has sent it. Throws with a message for the player if it doesn't. */
    suspend fun screenshot(): EarlyShot

    /** The folder the whole report was saved to, once the watch has sent everything. Throws with a message for the player if it doesn't. */
    suspend fun report(): File
}

/** Asks the watch for a report. A seam, so the view model can be tested without a watch. */
interface WatchReportSource {
    /** Sends the request for report [id] and returns at once, without waiting for the watch. Throws if the watch can't be reached. */
    suspend fun request(id: String): ReportRequest
}

/** The real source: the Data Layer. */
class DataLayerWatchReportSource @Inject constructor(@ApplicationContext private val context: Context) : WatchReportSource {
    override suspend fun request(id: String): ReportRequest = WatchReportReceiver.request(context, id)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WatchReportModule {
    @Binds
    abstract fun source(impl: DataLayerWatchReportSource): WatchReportSource
}

/**
 * Debug builds only: **Screenshot the watch**. [request] asks the watch for a report (its screenshot and everything it knows, see
 * [WatchReport]). The watch sends the picture first and on its own, and [onChannelOpened] hands it to the request, so the phone can
 * show it right away. The zip that follows goes into `files/watch-reports/<id>/`, where [WatchReportStore] keeps it for the
 * computer to pull (`tools/pull_watch_reports.sh`).
 */
object WatchReportReceiver {
    /** How long the watch gets to send its picture: it waits up to 15 s for the app to be on screen first. */
    private const val SCREENSHOT_TIMEOUT_MS = 40_000L

    /** How long the whole report gets, which is longer because the aerial images and logs go with it. */
    private const val REPORT_TIMEOUT_MS = 180_000L

    // Not tied to the listener service, which can stop as soon as it has handed over the channel.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, Request>()

    private class Request(val id: String, val cache: File) : ReportRequest {
        val screenshotAnswer = CompletableDeferred<EarlyShot>()
        val reportAnswer = CompletableDeferred<File>()

        override suspend fun screenshot(): EarlyShot = try {
            withTimeout(SCREENSHOT_TIMEOUT_MS) { screenshotAnswer.await() }
        } catch (e: TimeoutCancellationException) {
            error("The watch didn't send its screenshot.")
        }

        override suspend fun report(): File = try {
            withTimeout(REPORT_TIMEOUT_MS) { reportAnswer.await() }
        } catch (e: TimeoutCancellationException) {
            error("The watch didn't answer. Make sure the watch app is open and the debug build is installed on both.")
        } finally {
            pending.remove(id)
        }
    }

    /** Asks the watch for report [id]. Throws with a message for the player if the watch can't be reached. */
    suspend fun request(context: Context, id: String): ReportRequest {
        val request = Request(id, context.applicationContext.cacheDir)
        pending[id] = request
        try {
            val sent = runCatching { sendMessage(context, SyncPaths.DEBUG_REPORT_REQUEST, id.toByteArray()) }
            if (sent.isFailure) error("Couldn't reach the watch: ${sent.exceptionOrNull()?.message}")
            if (sent.getOrThrow() == 0) error("No watch is connected.")
        } catch (e: Throwable) {
            pending.remove(id)
            throw e
        }
        DebugLog.log("Report") { "asked the watch for report $id" }
        return request
    }

    fun onChannelOpened(context: Context, channel: ChannelClient.Channel) {
        val early = SyncPaths.decodeReportScreenshotChannel(channel.path)
        if (early != null) {
            receiveScreenshot(context, channel, early)
            return
        }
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
                pending[id]?.reportAnswer?.complete(folder)
            }.onFailure {
                DebugLog.log("Report") { "report $id from the watch was not kept: ${it.message}" }
                pending[id]?.reportAnswer?.completeExceptionally(IllegalStateException("The report from the watch was cut off. Try again."))
            }
        }
    }

    private fun receiveScreenshot(context: Context, channel: ChannelClient.Channel, early: SyncPaths.ReportScreenshotChannel) {
        val app = context.applicationContext
        scope.launch {
            val client = Wearable.getChannelClient(app)
            val result = runCatching {
                val bytes = client.getInputStream(channel).await().use { it.readBytes() }
                check(bytes.size.toLong() == early.bytes) { "got ${bytes.size} of ${early.bytes} bytes" }
                bytes
            }
            runCatching { client.close(channel).await() }
            val request = pending[early.id] ?: return@launch
            result.onSuccess { bytes ->
                DebugLog.log("Report") { "the screenshot of report ${early.id} arrived (${bytes.size} bytes)" }
                request.screenshotAnswer.complete(
                    if (early.picture) EarlyShot(File(request.cache, "watch-report-${early.id}.png").also { it.writeBytes(bytes) }, problem = null)
                    else EarlyShot(png = null, problem = String(bytes)),
                )
            }.onFailure {
                DebugLog.log("Report") { "the screenshot of report ${early.id} was cut off: ${it.message}" }
                request.screenshotAnswer.completeExceptionally(IllegalStateException("The screenshot from the watch was cut off."))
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
