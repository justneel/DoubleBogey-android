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

    private val headingFlow = MutableStateFlow<Double?>(null)

    /** The way the virtual player faces, in degrees clockwise from true north: the way they last walked. Null until they walk. */
    val heading: StateFlow<Double?> = headingFlow.asStateFlow()

    /** The round the virtual player was last placed on the tee for, so a round is only placed once. */
    var placedForRound: String? = null

    fun face(bearingDegrees: Double) {
        headingFlow.value = (bearingDegrees % 360.0 + 360.0) % 360.0
    }

    fun moveTo(p: LatLng) {
        positionFlow.value = p
    }
}
