package com.justneel.golfrangefinder.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives what the phone sends and hands it to [WatchDataIngester]. */
@AndroidEntryPoint
class WatchDataListenerService : WearableListenerService() {
    @Inject
    lateinit var ingester: WatchDataIngester

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        scope.launch { items.forEach { ingester.ingest(it) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
