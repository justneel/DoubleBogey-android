package com.justneel.golfrangefinder.phone.data.location

import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Reports the [LocationSimulator]'s position while the "Simulate location" setting is on, and the real GPS the rest of
 * the time. Release builds never simulate.
 */
class SimulatableLocationSource @Inject constructor(
    private val real: FusedPlayerLocationSource,
    private val simulator: LocationSimulator,
    private val settings: AppSettingsRepository,
) : PlayerLocationSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun locations(): Flow<PlayerLocation> = settings.settings.map { BuildConfig.DEBUG && it.simulateLocation }.flatMapLatest { simulating ->
        if (simulating) {
            simulator.position.filterNotNull().map { PlayerLocation(it, SIMULATED_ACCURACY_METERS, System.currentTimeMillis()) }
        } else {
            real.locations()
        }
    }

    private companion object {
        const val SIMULATED_ACCURACY_METERS = 4f
    }
}
