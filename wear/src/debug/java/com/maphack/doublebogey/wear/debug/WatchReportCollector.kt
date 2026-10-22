package com.maphack.doublebogey.wear.debug

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import com.google.android.gms.wearable.Wearable
import com.maphack.doublebogey.shared.debug.ReportDevice
import com.maphack.doublebogey.shared.debug.ReportImage
import com.maphack.doublebogey.shared.debug.ReportSession
import com.maphack.doublebogey.shared.debug.WatchReport
import com.maphack.doublebogey.shared.imagery.OVERVIEW_IMAGERY_REF
import com.maphack.doublebogey.shared.model.CourseJson
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.sync.SyncPaths
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.shared.round.ClubDistances
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.sim.SimulationController
import com.maphack.doublebogey.wear.data.sim.SimulationMode
import com.maphack.doublebogey.wear.haptics.Haptics
import com.maphack.doublebogey.wear.round.session.RoundSession
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume

/**
 * Debug builds only: answers **Screenshot the watch** on the phone. When the phone's request arrives
 * ([SyncPaths.DEBUG_REPORT_REQUEST]), the watch takes a picture of its screen and saves everything it knows that the screen came
 * from, as a [WatchReport]: the round, the player's position and tracking, GPS accuracy, compass, settings, bag, the aerial images,
 * what the screens published to [DebugUi], and the end of the debug log. It sends the picture to the phone first, on its own
 * ([SyncPaths.reportScreenshotChannel]), then the lot as one zip over a Data Layer channel ([SyncPaths.reportChannel]). Release builds have an empty version of this object.
 */
object WatchReportCollector {
    private const val LOG_LINES = 300
    private const val SCREENSHOT_TIMEOUT_MS = 4_000L
    private const val KEEP_UNSENT = 5

    /** How long to wait for the app to come on screen, so a player who has to raise their wrist can. */
    private const val VISIBLE_WAIT_MS = 15_000L

    /** What a report reads. The collector isn't injected, so it asks Hilt for these when a request arrives. */
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Parts {
        fun session(): RoundSession
        fun settings(): WatchSettingsRepository
        fun bag(): ClubBagRepository
        fun clubDistances(): ClubDistancesRepository
        fun simulation(): SimulationController
        fun simulationMode(): SimulationMode
        fun haptics(): Haptics
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The activity on screen, if any. A picture can only be taken of a window the player can see. */
    @Volatile
    private var resumed: WeakReference<Activity>? = null

    fun init(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumed = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (resumed?.get() === activity) resumed = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /**
     * Takes the report [reportId] and sends it to the phone node [phoneNodeId], which asked for it. With no node (a broadcast from a
     * computer, see [DebugDumpReceiver]), or when the phone can't be reached, the zip stays on the watch in `files/watch-reports-unsent/`.
     */
    fun onRequest(context: Context, reportId: String, phoneNodeId: String) {
        val app = context.applicationContext
        scope.launch {
            DebugLog.log("Report") { "the phone asked for report $reportId" }
            runCatching {
                // The picture goes first, on its own, so the phone can show it while the rest is collected.
                val captured = capture(app, reportId)
                if (phoneNodeId.isNotEmpty()) {
                    runCatching { sendScreenshot(app, phoneNodeId, reportId, captured) }
                        .onFailure { DebugLog.log("Report") { "the screenshot of report $reportId couldn't be sent early: ${it.message}" } }
                }
                val zip = build(app, reportId, captured)
                val sent = phoneNodeId.isNotEmpty() && runCatching { send(app, phoneNodeId, reportId, zip) }
                    .onFailure { DebugLog.log("Report") { "report $reportId couldn't be sent to the phone: ${it.message}" } }.isSuccess
                if (!sent) keep(app, reportId, zip)
            }.onFailure { DebugLog.log("Report") { "report $reportId failed: ${it.message}" } }
        }
    }

    /** The moment the report is about: the picture of the screen, or why there is none, and what the screens published at the same time. */
    private class Captured(val takenAtMs: Long, val png: ByteArray?, val problem: String?, val ui: JsonObject, val appVisible: Boolean)

    private suspend fun capture(context: Context, reportId: String): Captured {
        val parts = EntryPointAccessors.fromApplication(context, Parts::class.java)
        val now = System.currentTimeMillis()
        // One pulse says the request arrived. With the screen off, the watch waits a while for the player to raise their wrist.
        parts.haptics().saved()
        val activity = withTimeoutOrNull(VISIBLE_WAIT_MS) {
            while (resumed?.get() == null) delay(200)
            resumed?.get()
        }
        // The screens' own state is read on the main thread, because it comes from Compose state, as does the picture.
        val (png, problem, ui) = withContext(Dispatchers.Main) {
            val picture = if (activity == null) null to "the app was not on screen for ${VISIBLE_WAIT_MS / 1000} s after the request (the watch screen was off, or another app was showing)" else screenshot(activity)
            Triple(picture.first, picture.second, uiWithSimulation(parts))
        }
        DebugLog.log("Report") { "report $reportId captured: screenshot=${png?.size ?: "none ($problem)"}" }
        return Captured(now, png, problem, ui, appVisible = activity != null)
    }

    private suspend fun build(context: Context, reportId: String, captured: Captured): ByteArray {
        val parts = EntryPointAccessors.fromApplication(context, Parts::class.java)
        val (png, problem, ui) = Triple(captured.png, captured.problem, captured.ui)
        val session = parts.session().state.value
        val round = session.round
        val settings = parts.settings().settings.first()
        val images = mutableListOf<Pair<ReportImage, Pair<File, File>>>()
        if (round != null) {
            val refs = listOfNotNull(round.currentHole.ref, round.nextHole?.ref, OVERVIEW_IMAGERY_REF)
            refs.forEach { ref ->
                val folder = File(File(context.filesDir, "imagery"), "${round.course.osmId}")
                val jpeg = File(folder, "$ref.jpg")
                val bounds = File(folder, "$ref.json")
                if (jpeg.exists() && bounds.exists()) {
                    images += ReportImage(round.course.osmId, ref, "images/${round.course.osmId}-$ref.jpg", "images/${round.course.osmId}-$ref.json") to (jpeg to bounds)
                }
            }
        }
        val log = DebugLog.entries().take(LOG_LINES).asReversed()
        val report = WatchReport(
            id = reportId,
            takenAtMs = captured.takenAtMs,
            app = "${BuildConfig.VERSION_NAME} debug",
            device = device(context, appVisible = captured.appVisible),
            settings = settings,
            session = ReportSession(
                round = round?.let(RoundEngine::snapshot),
                tracking = session.tracking,
                loading = session.loading,
                error = session.error,
                finishedRoundId = session.finishedRoundId,
                hasGpsFix = session.hasGpsFix,
                accuracyMeters = session.accuracyMeters,
            ),
            bag = parts.bag().bag.first(),
            clubDistances = runCatching { parts.clubDistances().distances.first() }.getOrDefault(ClubDistances()),
            images = images.map { it.first },
            ui = ui,
            screenshot = png?.let { WatchReport.SCREENSHOT_FILE },
            screenshotProblem = problem,
            log = log,
        )
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            fun add(name: String, content: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
            add(WatchReport.FILE, report.toJson().toByteArray())
            png?.let { add(WatchReport.SCREENSHOT_FILE, it) }
            round?.let { add(WatchReport.COURSE_FILE, CourseJson.encode(it.course).toByteArray()) }
            add(WatchReport.LOG_FILE, log.joinToString("\n").toByteArray())
            images.forEach { (image, files) ->
                add(image.jpeg, files.first.readBytes())
                add(image.bounds, files.second.readBytes())
            }
        }
        DebugLog.log("Report") { "report $reportId built: ${bytes.size()} bytes, screenshot=${png?.size ?: "none ($problem)"}, ${images.size} images" }
        return bytes.toByteArray()
    }

    /** What the screens published, with the watch's virtual player added: the simulated position and heading, and whether they are in use. */
    private fun uiWithSimulation(parts: Parts): JsonObject {
        val published = DebugUi.snapshot()
        val simulated = buildJsonObject {
            put("enabled", parts.simulationMode().enabled.value)
            parts.simulation().position.value?.let { put("lat", it.lat); put("lon", it.lon) }
            put("heading", parts.simulation().heading.value)
        }
        return JsonObject(published + ("simulation" to simulated))
    }

    private fun device(context: Context, appVisible: Boolean): ReportDevice {
        val metrics = context.resources.displayMetrics
        val config = context.resources.configuration
        return ReportDevice(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            sdk = Build.VERSION.SDK_INT,
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            widthDp = config.screenWidthDp,
            heightDp = config.screenHeightDp,
            density = metrics.density,
            fontScale = config.fontScale,
            round = config.isScreenRound,
            locale = Locale.getDefault().toLanguageTag(),
            timeZone = TimeZone.getDefault().id,
            appVisible = appVisible,
        )
    }

    /** A PNG of the activity's window, or null and the reason. */
    private suspend fun screenshot(activity: Activity): Pair<ByteArray?, String?> {
        val window = activity.window
        val view = window.decorView
        if (view.width == 0 || view.height == 0) return null to "the window has no size yet"
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val result = withTimeoutOrNull(SCREENSHOT_TIMEOUT_MS) {
            suspendCancellableCoroutine<Int> { continuation ->
                runCatching {
                    PixelCopy.request(window, bitmap, { continuation.resume(it) }, Handler(Looper.getMainLooper()))
                }.onFailure { continuation.resume(-1) }
            }
        }
        if (result != PixelCopy.SUCCESS) return null to "the screen copy ${if (result == null) "timed out" else "failed with code $result"}"
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray() to null
    }

    /** Keeps a report that didn't reach the phone, with the last few before it. Pull it with `adb exec-out run-as com.maphack.doublebogey cat files/watch-reports-unsent/<id>.zip`. */
    private fun keep(context: Context, reportId: String, zip: ByteArray) {
        val folder = File(context.filesDir, "watch-reports-unsent").also { it.mkdirs() }
        File(folder, "$reportId.zip").writeBytes(zip)
        folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP_UNSENT).forEach { it.delete() }
        DebugLog.log("Report") { "report $reportId kept on the watch: files/watch-reports-unsent/$reportId.zip" }
    }

    private suspend fun sendScreenshot(context: Context, nodeId: String, reportId: String, captured: Captured) {
        val picture = captured.png != null
        val bytes = captured.png ?: (captured.problem ?: "the watch didn't say why").toByteArray()
        val channels = Wearable.getChannelClient(context)
        val channel = channels.openChannel(nodeId, SyncPaths.reportScreenshotChannel(reportId, bytes.size.toLong(), picture)).await()
        try {
            channels.getOutputStream(channel).await().use { it.write(bytes) }
        } finally {
            runCatching { channels.close(channel).await() }
        }
        DebugLog.log("Report") { "the screenshot of report $reportId sent to the phone (${bytes.size} bytes)" }
    }

    private suspend fun send(context: Context, nodeId: String, reportId: String, zip: ByteArray) {
        val channels = Wearable.getChannelClient(context)
        val channel = channels.openChannel(nodeId, SyncPaths.reportChannel(reportId, zip.size.toLong())).await()
        try {
            channels.getOutputStream(channel).await().use { it.write(zip) }
        } finally {
            runCatching { channels.close(channel).await() }
        }
        DebugLog.log("Report") { "report $reportId sent to the phone (${zip.size} bytes)" }
    }
}
