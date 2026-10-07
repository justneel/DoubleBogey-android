package com.justneel.golfrangefinder.wear.data.sim

import com.justneel.golfrangefinder.wear.BuildConfig
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the watch follows the phone's virtual player, and not its own GPS and compass. Only debug builds can: a release
 * build never simulates. In a debug build it follows the phone's **Simulate location** setting, and simulates until the phone
 * has said, so a watch on its own, such as the emulator, still has a player to move.
 */
@Singleton
class SimulationMode @Inject constructor(settings: WatchSettingsRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val enabled: StateFlow<Boolean> = settings.settings
        .map { BuildConfig.SIMULATE_SENSORS && it.simulateLocation }
        .stateIn(scope, SharingStarted.Eagerly, BuildConfig.SIMULATE_SENSORS)
}
