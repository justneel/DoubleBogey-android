package com.maphack.doublebogey.phone.sync

import com.maphack.doublebogey.phone.debug.DebugLog
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.maphack.doublebogey.phone.debug.SensorLogReceiver
import com.maphack.doublebogey.phone.debug.SwingDataLog
import com.maphack.doublebogey.phone.debug.WatchLogReceiver
import com.maphack.doublebogey.phone.debug.WatchReportReceiver
import com.google.android.gms.wearable.ChannelClient
import com.maphack.doublebogey.shared.sync.SyncPaths
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives the watch's copy of the round in progress and hands it to [PhoneDataIngester]. */
@AndroidEntryPoint
class PhoneDataListenerService : WearableListenerService() {
    @Inject
    lateinit var ingester: PhoneDataIngester

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        DebugLog.log("Phone listener") { "data changed: ${events.map { (if (it.type == DataEvent.TYPE_CHANGED) "set " else "deleted ") + it.dataItem.uri.path }}" }
        scope.launch { items.forEach { ingester.ingest(it) } }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == SyncPaths.DEBUG_SWING_DATA) SwingDataLog.save(this, event.data)
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        SensorLogReceiver.onChannelOpened(this, channel)
        WatchLogReceiver.onChannelOpened(this, channel)
        WatchReportReceiver.onChannelOpened(this, channel)
    }
}

/**
 * Takes in what the watch sends. It outlives the listener service, which the system stops as soon as the callback returns: work
 * tied to the service was cancelled halfway.
 */
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
