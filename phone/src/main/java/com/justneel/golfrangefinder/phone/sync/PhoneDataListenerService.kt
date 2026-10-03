package com.justneel.golfrangefinder.phone.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import com.justneel.golfrangefinder.datalayer.readJson
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.round.RoundJson
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives finished rounds from the watch and saves them. */
@AndroidEntryPoint
class PhoneDataListenerService : WearableListenerService() {
    @Inject
    lateinit var roundRepository: RoundRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is released when this method returns, so keep frozen copies of the items.
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
        scope.launch {
            items.forEach { item ->
                val path = item.uri.path ?: return@forEach
                if (!SyncPaths.isRound(path)) return@forEach
                val json = runCatching { readJson(this@PhoneDataListenerService, item) }.getOrNull() ?: return@forEach
                runCatching { roundRepository.save(RoundJson.decode(json)) }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
