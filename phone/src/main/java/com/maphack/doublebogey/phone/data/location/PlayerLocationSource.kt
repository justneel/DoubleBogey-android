package com.maphack.doublebogey.phone.data.location

import com.maphack.doublebogey.shared.geo.LatLng
import kotlinx.coroutines.flow.Flow

/** One GPS fix. */
data class PlayerLocation(
    val position: LatLng,
    val accuracyMeters: Float,
    val timestampMs: Long,
)

/** Where the player is, as the phone's GPS reports it, for the map during a round. */
interface PlayerLocationSource {
    /** A fix every second or two while collected. Ends at once if location permission is missing. */
    fun locations(): Flow<PlayerLocation>
}
