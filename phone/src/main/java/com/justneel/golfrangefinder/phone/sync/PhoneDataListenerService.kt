package com.justneel.golfrangefinder.phone.sync

import com.justneel.golfrangefinder.phone.debug.DebugLog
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

/** Receives the watch's copy of the round in progress and hands it to [PhoneDataIngester]. */
@AndroidEntryPoint
class PhoneDataListenerService : WearableListenerService() {
    @Inject
    lateinit var ingester: PhoneDataIngester

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        DebugLog.log("Phone listener") { "data changed: ${events.map { (if (it.type == DataEvent.TYPE_CHANGED) "set " else "deleted ") + it.dataItem.uri.path }}" }
        scope.launch { items.forEach { ingester.ingest(it) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
