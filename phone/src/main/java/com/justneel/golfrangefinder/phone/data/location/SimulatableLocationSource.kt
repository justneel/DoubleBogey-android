package com.justneel.golfrangefinder.phone.data.location

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/** Reports the [LocationSimulator]'s position while it has one, and the real GPS the rest of the time. */
class SimulatableLocationSource @Inject constructor(
    private val real: FusedPlayerLocationSource,
    private val simulator: LocationSimulator,
) : PlayerLocationSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun locations(): Flow<PlayerLocation> = simulator.position.flatMapLatest { simulated ->
        if (simulated == null) {
            real.locations()
        } else {
            flowOf(PlayerLocation(simulated, SIMULATED_ACCURACY_METERS, System.currentTimeMillis()))
        }
    }

    private companion object {
        const val SIMULATED_ACCURACY_METERS = 4f
    }
}
