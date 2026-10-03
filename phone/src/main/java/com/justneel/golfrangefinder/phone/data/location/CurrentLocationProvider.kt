package com.justneel.golfrangefinder.phone.data.location

import com.justneel.golfrangefinder.shared.geo.LatLng

/** Finds where the phone is right now. */
interface CurrentLocationProvider {
    /** The phone's position, or null if location permission is missing or no fix is available. */
    suspend fun currentPosition(): LatLng?
}
