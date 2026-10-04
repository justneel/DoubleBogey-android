package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Asks Google Play services every few seconds whether a watch with this app on it is reachable. A watch that's paired
 * and connected but doesn't have the app doesn't count, because nothing sent to it would be read.
 */
class DataLayerWatchConnection @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchConnection {
    override fun connected(): Flow<Boolean> = flow {
        while (true) {
            emit(
                runCatching {
                    Wearable.getCapabilityClient(context)
                        .getCapability(SyncPaths.WATCH_APP_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await().nodes.isNotEmpty()
                }.getOrDefault(false),
            )
            delay(POLL_MS)
        }
    }.distinctUntilChanged()

    private companion object {
        const val POLL_MS = 5_000L
    }
}
