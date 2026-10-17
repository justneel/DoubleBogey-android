package com.maphack.doublebogey.phone.sync

import android.content.Context
import com.maphack.doublebogey.datalayer.sendMessage
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.sync.SyncPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Sends the debug controls to the watch as Data Layer messages. A send that fails, such as with no watch connected, is dropped. */
class DataLayerWatchDebugLink @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchDebugLink {
    override suspend fun sendPosition(position: LatLng) {
        runCatching { sendMessage(context, SyncPaths.DEBUG_POSITION, SyncPaths.encodePosition(position)) }
    }
}
