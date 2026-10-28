package com.maphack.doublebogey.wear.sync

import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.WatchLogStream
import com.maphack.doublebogey.wear.debug.WatchReportCollector
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.maphack.doublebogey.shared.sync.SyncPaths
import com.maphack.doublebogey.wear.data.sim.SimulationController
import com.maphack.doublebogey.wear.data.sim.SimulationMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives what the phone sends and hands it to [WatchDataIngester]. In builds that simulate sensors, it also acts on the phone's debug messages. */
@AndroidEntryPoint
class WatchDataListenerService : WearableListenerService() {
    @Inject
    lateinit var ingester: WatchDataIngester

    @Inject
    lateinit var simulation: SimulationController

    @Inject
    lateinit var simulationMode: SimulationMode

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        DebugLog.log("Watch listener") { "data changed: ${events.map { (if (it.type == DataEvent.TYPE_CHANGED) "set " else "deleted ") + it.dataItem.uri.path }}" }
        val deleted = events.filter { it.type == DataEvent.TYPE_DELETED }.mapNotNull { it.dataItem.uri.path }
        scope.launch {
            items.forEach { ingester.ingest(it) }
            deleted.forEach { ingester.onDeleted(it) }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        // The phone has the sensor log segment named in the message: debug builds can delete their copy.
        if (event.path == SyncPaths.DEBUG_WATCH_LOG_SAVED) WatchLogStream.onSavedByPhone(String(event.data))
        if (event.path == SyncPaths.DEBUG_SENSOR_LOG_SAVED) {
            SensorLog.onSavedByPhone(String(event.data))
            return
        }
        // The phone asked for a screenshot and the state behind it (debug builds only: the release collector does nothing).
        if (event.path == SyncPaths.DEBUG_REPORT_REQUEST) {
            WatchReportCollector.onRequest(this, String(event.data), event.sourceNodeId)
            return
        }
        if (!simulationMode.enabled.value) return
        when (event.path) {
            SyncPaths.DEBUG_POSITION -> SyncPaths.decodePosition(event.data)?.let(simulation::teleport)
        }
    }

}

/**
 * Takes in what the phone sends. It outlives the listener service: the system stops the service as soon as onDataChanged returns,
 * and work tied to the service was cancelled halfway, so on Monday's round the watch lost the bag (with the club swings), the
 * settings, the club distances, courses and images.
 */
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
