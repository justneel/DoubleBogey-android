package com.justneel.golfrangefinder.phone.data.location

import com.justneel.golfrangefinder.shared.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A virtual player for testing away from the course. While [position] is set, the phone's map uses it in place of
 * the GPS. Only the debug controls on the round screen set it, so release builds always read the real GPS.
 */
@Singleton
class LocationSimulator @Inject constructor() {
    private val positionFlow = MutableStateFlow<LatLng?>(null)

    /** Where the virtual player stands, or null while the real GPS is in use. */
    val position: StateFlow<LatLng?> = positionFlow.asStateFlow()

    fun moveTo(p: LatLng) {
        positionFlow.value = p
    }

    /** Goes back to the real GPS. */
    fun stop() {
        positionFlow.value = null
    }
}
