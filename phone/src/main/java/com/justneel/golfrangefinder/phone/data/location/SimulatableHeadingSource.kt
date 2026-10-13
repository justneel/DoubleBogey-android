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
 * Reports the [LocationSimulator]'s heading while the "Simulate location" setting is on, and the real compass the rest
 * of the time. Release builds never simulate.
 */
class SimulatableHeadingSource @Inject constructor(
    private val real: SensorHeadingSource,
    private val simulator: LocationSimulator,
    private val settings: AppSettingsRepository,
) : HeadingSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun headings(): Flow<CompassHeading> = settings.settings.map { BuildConfig.DEBUG && it.simulateLocation }.flatMapLatest { simulating ->
        if (simulating) simulator.heading.filterNotNull().map { CompassHeading(it.toFloat(), magnetic = false) } else real.headings()
    }
}
