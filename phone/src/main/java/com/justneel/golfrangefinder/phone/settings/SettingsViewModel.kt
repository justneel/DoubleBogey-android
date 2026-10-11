package com.justneel.golfrangefinder.phone.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.Async
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.Loading
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.phone.Uninitialized
import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.phone.data.server.ServerSettings
import com.justneel.golfrangefinder.phone.data.server.ServerSettingsRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettings
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.sync.WatchSync
import com.justneel.golfrangefinder.shared.api.GolfApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsViewState(
    /** Send rounds to the watch and open its app when a round starts. */
    val watchEnabled: Boolean = true,
    /** Ask for a thumbs up or down after each shot. */
    val rateHits: Boolean = true,
    /** Buzz the watch when it detects a swing. */
    val swingVibration: Boolean = true,
    /** Download aerial map images. Off draws the maps from the hole's shapes. */
    val aerialImagery: Boolean = true,
    /** Use a virtual player instead of the GPS. */
    val simulateLocation: Boolean = false,
    /** Keep the last course's map tiles after its round. */
    val keepCourseTiles: Boolean = true,
    /** Have the watch record its motion around each swing, for tuning swing detection. */
    val recordSwingData: Boolean = false,
    /** The debug switches are for debug builds only. */
    val showDebug: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettingsRepository,
    private val watchSync: WatchSync,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SettingsViewState(showDebug = BuildConfig.DEBUG))
    val uiState: StateFlow<SettingsViewState> = uiStateFlow.asStateFlow()

    init {
        appSettings.settings
            .onEach { settings -> uiStateFlow.update { it.copy(watchEnabled = settings.watchEnabled, rateHits = settings.rateHits, swingVibration = settings.swingVibration, aerialImagery = settings.aerialImagery, simulateLocation = settings.simulateLocation, keepCourseTiles = settings.keepCourseTiles, recordSwingData = settings.recordSwingData) } }
            .launchIn(viewModelScope)
    }

    fun onWatchEnabledChanged(enabled: Boolean) = changeAppSettings { it.copy(watchEnabled = enabled) }

    fun onRateHitsChanged(enabled: Boolean) = changeAppSettings { it.copy(rateHits = enabled) }

    fun onSwingVibrationChanged(enabled: Boolean) = changeAppSettings { it.copy(swingVibration = enabled) }

    fun onAerialImageryChanged(enabled: Boolean) = changeAppSettings { it.copy(aerialImagery = enabled) }

    fun onSimulateLocationChanged(enabled: Boolean) = changeAppSettings { it.copy(simulateLocation = enabled) }

    fun onKeepCourseTilesChanged(enabled: Boolean) = changeAppSettings { it.copy(keepCourseTiles = enabled) }

    fun onRecordSwingDataChanged(enabled: Boolean) = changeAppSettings { it.copy(recordSwingData = enabled) }

    /** Saves the change, then tells the watch. The settings go even while the watch is off, so it has them when it's turned on. */
    private fun changeAppSettings(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = change(appSettings.settings.first())
            appSettings.save(updated)
            runCatching { watchSync.sendSettings(updated.forWatch) }
        }
    }
}
