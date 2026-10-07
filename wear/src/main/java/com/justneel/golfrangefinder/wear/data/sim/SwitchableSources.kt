package com.justneel.golfrangefinder.wear.data.sim

import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.heading.SensorHeadingSource
import com.justneel.golfrangefinder.wear.data.location.FusedLocationSource
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.location.PlayerLocation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import javax.inject.Inject

/** The watch's real GPS, or the phone's virtual player, switching as [SimulationMode] does. */
@OptIn(ExperimentalCoroutinesApi::class)
class SwitchableLocationSource @Inject constructor(
    private val mode: SimulationMode,
    private val real: FusedLocationSource,
    private val simulated: SimulatedLocationSource,
) : LocationSource {
    override fun locations(): Flow<PlayerLocation> = mode.enabled.flatMapLatest { if (it) simulated.locations() else real.locations() }
}

/** The watch's compass, or the virtual player's heading, switching as [SimulationMode] does. */
@OptIn(ExperimentalCoroutinesApi::class)
class SwitchableHeadingSource @Inject constructor(
    private val mode: SimulationMode,
    private val real: SensorHeadingSource,
    private val simulated: SimulatedHeadingSource,
) : HeadingSource {
    override fun headingDegrees(): Flow<Float> = mode.enabled.flatMapLatest { if (it) simulated.headingDegrees() else real.headingDegrees() }
}
