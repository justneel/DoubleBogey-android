package com.justneel.golfrangefinder.wear.di

import com.justneel.golfrangefinder.wear.BuildConfig
import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.heading.SensorHeadingSource
import com.justneel.golfrangefinder.wear.data.location.FusedLocationSource
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.sim.SimulatedHeadingSource
import com.justneel.golfrangefinder.wear.data.sim.SimulatedLocationSource
import com.justneel.golfrangefinder.wear.data.sim.SimulatedSwingSource
import com.justneel.golfrangefinder.wear.data.swing.SensorSwingSource
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

/**
 * Chooses between the watch's real sensors and the simulated ones. Debug builds simulate
 * (see `SIMULATE_SENSORS` in `wear/build.gradle.kts`).
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SensorModule {
    @Provides
    fun provideLocationSource(real: Provider<FusedLocationSource>, simulated: Provider<SimulatedLocationSource>): LocationSource =
        if (BuildConfig.SIMULATE_SENSORS) simulated.get() else real.get()

    @Provides
    fun provideSwingSource(real: Provider<SensorSwingSource>, simulated: Provider<SimulatedSwingSource>): SwingSource =
        if (BuildConfig.SIMULATE_SENSORS) simulated.get() else real.get()

    @Provides
    fun provideHeadingSource(real: Provider<SensorHeadingSource>, simulated: Provider<SimulatedHeadingSource>): HeadingSource =
        if (BuildConfig.SIMULATE_SENSORS) simulated.get() else real.get()
}
