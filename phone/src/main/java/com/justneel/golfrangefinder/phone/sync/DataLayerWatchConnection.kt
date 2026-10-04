package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** Asks Google Play services which devices are connected, every few seconds. */
class DataLayerWatchConnection @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchConnection {
    override fun connected(): Flow<Boolean> = flow {
        while (true) {
            emit(runCatching { Wearable.getNodeClient(context).connectedNodes.await().isNotEmpty() }.getOrDefault(false))
            delay(POLL_MS)
        }
    }.distinctUntilChanged()

    private companion object {
        const val POLL_MS = 5_000L
    }
}
