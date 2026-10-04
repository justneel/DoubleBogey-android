package com.justneel.golfrangefinder.phone.sync

import com.justneel.golfrangefinder.shared.geo.LatLng

/** Debug controls that drive the watch's simulated sensors, so you can test a round without walking the course. */
interface WatchDebugLink {
    /** Moves the watch's virtual player. */
    suspend fun sendPosition(position: LatLng)

    /** Makes the watch's virtual player swing a club. */
    suspend fun sendSwing()
}
