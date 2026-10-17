package com.maphack.doublebogey.phone.data.location

import com.maphack.doublebogey.shared.geo.LatLng

/** Finds where the phone is right now. */
interface CurrentLocationProvider {
    /** The phone's position, or null if location permission is missing or no fix is available. */
    suspend fun currentPosition(): LatLng?
}
