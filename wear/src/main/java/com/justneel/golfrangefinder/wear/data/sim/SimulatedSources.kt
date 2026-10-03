package com.justneel.golfrangefinder.wear.data.sim

import com.justneel.golfrangefinder.wear.data.swing.SwingEvent
import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.location.PlayerLocation
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SimulatedLocationSource @Inject constructor(
    private val simulation: SimulationController,
) : LocationSource {
    override fun locations(): Flow<PlayerLocation> =
        simulation.position.filterNotNull().map { PlayerLocation(it, accuracyMeters = 4f, timestampMs = System.currentTimeMillis()) }
}

class SimulatedSwingSource @Inject constructor(
    private val simulation: SimulationController,
) : SwingSource {
    override fun swings(): Flow<SwingEvent> = simulation.swings
}

class SimulatedHeadingSource @Inject constructor(
    private val simulation: SimulationController,
) : HeadingSource {
    override fun headingDegrees(): Flow<Float> = simulation.heading
}
