package com.justneel.golfrangefinder.wear.data.sim

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimulationModeTest {
    private val settings = MutableStateFlow(WatchSettings(simulateLocation = true))

    private val repository = object : WatchSettingsRepository {
        override val settings = this@SimulationModeTest.settings
        override suspend fun save(settings: WatchSettings) { this@SimulationModeTest.settings.value = settings }
    }

    @Test
    fun aDebugWatchFollowsThePhonesSimulateLocationSetting() = runTest {
        val mode = SimulationMode(repository)
        // Debug unit tests run with the debug build's flags, so the watch can simulate.
        assertThat(mode.enabled.value).isTrue()

        settings.value = WatchSettings(simulateLocation = false)
        // The mode follows the setting on its own scope, so give it a moment.
        for (i in 1..50) { if (!mode.enabled.value) break; Thread.sleep(20) }

        assertThat(mode.enabled.value).isFalse()
    }
}
