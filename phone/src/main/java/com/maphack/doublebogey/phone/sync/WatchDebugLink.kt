package com.maphack.doublebogey.phone.sync

import com.maphack.doublebogey.shared.geo.LatLng

/** Debug controls that drive the watch's simulated sensors, so you can test a round without walking the course. */
interface WatchDebugLink {
    /** Moves the watch's virtual player. */
    suspend fun sendPosition(position: LatLng)
}
