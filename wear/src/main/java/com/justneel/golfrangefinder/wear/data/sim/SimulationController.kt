package com.justneel.golfrangefinder.wear.data.sim

import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.wear.data.swing.SwingEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A virtual player, for debug builds. The emulator has no GPS track and nobody swings a club at it,
 * so the debug controls move this player and fire swings instead.
 */
@Singleton
class SimulationController @Inject constructor() {
    private val positionFlow = MutableStateFlow<LatLng?>(null)
    val position: StateFlow<LatLng?> = positionFlow.asStateFlow()

    private val swingFlow = MutableSharedFlow<SwingEvent>(extraBufferCapacity = 8)
    val swings: SharedFlow<SwingEvent> = swingFlow.asSharedFlow()

    private val headingFlow = MutableStateFlow(0f)
    val heading: StateFlow<Float> = headingFlow.asStateFlow()

    fun teleport(to: LatLng) {
        positionFlow.value = to
    }

    fun swing(nowMs: Long = System.currentTimeMillis()) {
        swingFlow.tryEmit(SwingEvent(timestampMs = nowMs, peakDegPerSec = 900.0, durationMs = 700))
    }

    fun face(headingDegrees: Float) {
        headingFlow.value = headingDegrees
    }
}
