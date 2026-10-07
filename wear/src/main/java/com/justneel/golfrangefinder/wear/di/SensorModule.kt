package com.justneel.golfrangefinder.wear.di

import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.location.LocationSource
import com.justneel.golfrangefinder.wear.data.sim.SwitchableHeadingSource
import com.justneel.golfrangefinder.wear.data.sim.SwitchableLocationSource
import com.justneel.golfrangefinder.wear.data.swing.SensorSwingSource
import com.justneel.golfrangefinder.wear.data.swing.SwingSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Chooses between the watch's real sensors and the simulated ones. A debug build follows the phone's **Simulate location**
 * setting (see [SimulationMode]), and a release build always reads the real sensors. Swings always come from the real
 * gyroscope, so detection can be tried on a watch while the player walks a simulated course.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SensorModule {
    @Provides
    fun provideLocationSource(source: SwitchableLocationSource): LocationSource = source

    @Provides
    fun provideSwingSource(real: SensorSwingSource): SwingSource = real

    @Provides
    fun provideHeadingSource(source: SwitchableHeadingSource): HeadingSource = source
}
