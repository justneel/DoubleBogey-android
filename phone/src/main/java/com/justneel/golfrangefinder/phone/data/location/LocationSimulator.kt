package com.justneel.golfrangefinder.phone.data.location

import com.justneel.golfrangefinder.shared.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A virtual player for testing away from the course. While the "Simulate location" setting is on, the phone's map
 * uses [position] in place of the GPS. The setting is only in debug builds, so release builds always read the real GPS.
 */
@Singleton
class LocationSimulator @Inject constructor() {
    private val positionFlow = MutableStateFlow<LatLng?>(null)

    /** Where the virtual player stands, or null until something places it. */
    val position: StateFlow<LatLng?> = positionFlow.asStateFlow()

    /** The round the virtual player was last placed on the tee for, so a round is only placed once. */
    var placedForRound: String? = null

    fun moveTo(p: LatLng) {
        positionFlow.value = p
    }
}
