package com.maphack.doublebogey.wear.data.location

import com.maphack.doublebogey.shared.geo.LatLng
import kotlinx.coroutines.flow.Flow

data class PlayerLocation(
    val position: LatLng,
    val accuracyMeters: Float,
    val timestampMs: Long,
)

/** Where the player is. The watch's GPS provides this during a round. */
interface LocationSource {
    fun locations(): Flow<PlayerLocation>
}
