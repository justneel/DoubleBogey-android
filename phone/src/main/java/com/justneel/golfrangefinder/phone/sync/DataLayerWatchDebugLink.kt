package com.justneel.golfrangefinder.phone.sync

import android.content.Context
import com.justneel.golfrangefinder.datalayer.sendMessage
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Sends the debug controls to the watch as Data Layer messages. A send that fails, such as with no watch connected, is dropped. */
class DataLayerWatchDebugLink @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchDebugLink {
    override suspend fun sendPosition(position: LatLng) {
        runCatching { sendMessage(context, SyncPaths.DEBUG_POSITION, SyncPaths.encodePosition(position)) }
    }

    override suspend fun sendSwing() {
        runCatching { sendMessage(context, SyncPaths.DEBUG_SWING) }
    }
}
