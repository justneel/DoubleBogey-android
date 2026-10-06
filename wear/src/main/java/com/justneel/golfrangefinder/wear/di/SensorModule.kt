package com.justneel.golfrangefinder.wear.di

import com.justneel.golfrangefinder.wear.BuildConfig
import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.heading.SensorHeadingSource
import com.justneel.golfrangefinder.wear.data.location.FusedLocationSource
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.sim.SimulatedHeadingSource
import com.justneel.golfrangefinder.wear.data.sim.SimulatedLocationSource
import com.justneel.golfrangefinder.wear.data.swing.SensorSwingSource
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

/**
 * Chooses between the watch's real sensors and the simulated ones. Debug builds simulate the location and heading
 * (see `SIMULATE_SENSORS` in `wear/build.gradle.kts`). Swings always come from the real gyroscope, so detection
 * can be tried on a watch while the player walks a simulated course.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SensorModule {
    @Provides
    fun provideLocationSource(real: Provider<FusedLocationSource>, simulated: Provider<SimulatedLocationSource>): LocationSource =
        if (BuildConfig.SIMULATE_SENSORS) simulated.get() else real.get()

    @Provides
    fun provideSwingSource(real: SensorSwingSource): SwingSource = real

    @Provides
    fun provideHeadingSource(real: Provider<SensorHeadingSource>, simulated: Provider<SimulatedHeadingSource>): HeadingSource =
        if (BuildConfig.SIMULATE_SENSORS) simulated.get() else real.get()
}
