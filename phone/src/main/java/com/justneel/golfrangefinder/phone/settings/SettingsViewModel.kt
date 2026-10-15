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
import com.justneel.golfrangefinder.phone.data.health.ExerciseWriter
import com.justneel.golfrangefinder.phone.data.settings.AppSettings
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.shared.settings.TrackingTuning
import com.justneel.golfrangefinder.shared.settings.WatchSettings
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
    /** Detect swings on the watch and ask for a club. Off, shots are added by hand. */
    val autoShotTracking: Boolean = true,
    /** Buzz the watch when it detects a swing. */
    val swingVibration: Boolean = true,
    /** Download aerial map images. Off draws the maps from the hole's shapes. */
    val aerialImagery: Boolean = true,
    /** Show the club recommended for the distance to the pin. */
    val recommendClub: Boolean = true,
    /** Count the climb or drop to the pin in the recommended club. */
    val playsLike: Boolean = true,
    /** Use a virtual player instead of the GPS. */
    val simulateLocation: Boolean = false,
    /** Keep the last course's map tiles after its round. */
    val keepCourseTiles: Boolean = true,
    /** Have the watch record its motion around each swing, for tuning swing detection. */
    val recordSwingData: Boolean = false,
    /** Have the watch append every sensor reading to a log it keeps. */
    val recordAllSensors: Boolean = false,
    /** How easily the watch detects a swing, from -5 (hard) to 5 (easy). Debug builds only. */
    val swingSensitivity: Int = 0,
    /** The limits for swings and tees. Debug builds only. */
    val tuning: TrackingTuning = TrackingTuning(),
    /** Record rounds as a golf exercise in Health Connect. */
    val recordExercise: Boolean = false,
    /** False when Health Connect isn't installed or needs an update, so the switch can't be turned on. */
    val healthAvailable: Boolean = true,
    /** The debug switches are for debug builds only. */
    val showDebug: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettingsRepository,
    private val watchSync: WatchSync,
    private val exerciseWriter: ExerciseWriter,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SettingsViewState(showDebug = BuildConfig.DEBUG, healthAvailable = exerciseWriter.isAvailable()))
    val uiState: StateFlow<SettingsViewState> = uiStateFlow.asStateFlow()

    init {
        appSettings.settings
            .onEach { settings -> uiStateFlow.update { it.copy(watchEnabled = settings.watchEnabled, rateHits = settings.rateHits, autoShotTracking = settings.autoShotTracking, swingSensitivity = settings.swingSensitivity, tuning = settings.tuning, swingVibration = settings.swingVibration, aerialImagery = settings.aerialImagery, recommendClub = settings.recommendClub, playsLike = settings.playsLike, simulateLocation = settings.simulateLocation, keepCourseTiles = settings.keepCourseTiles, recordSwingData = settings.recordSwingData, recordAllSensors = settings.recordAllSensors, recordExercise = settings.recordExercise) } }
            .launchIn(viewModelScope)
    }

    fun onWatchEnabledChanged(enabled: Boolean) = changeAppSettings { it.copy(watchEnabled = enabled) }

    fun onRateHitsChanged(enabled: Boolean) = changeAppSettings { it.copy(rateHits = enabled) }

    fun onAutoShotTrackingChanged(enabled: Boolean) = changeAppSettings { it.copy(autoShotTracking = enabled) }

    /** Makes the watch detect swings more easily (+1) or less easily (-1), within the range the watch understands. */
    fun onSwingSensitivityStep(step: Int) = changeAppSettings {
        it.copy(swingSensitivity = (it.swingSensitivity + step).coerceIn(WatchSettings.MIN_SWING_SENSITIVITY, WatchSettings.MAX_SWING_SENSITIVITY))
    }

    /** Moves one limit up (+1) or down (-1) by its step, within its range. */
    fun onTuningStep(knob: TrackingTuning.Knob, step: Int) = changeAppSettings { it.copy(tuning = it.tuning.stepped(knob, step)) }

    fun onTuningReset() = changeAppSettings { it.copy(tuning = TrackingTuning()) }

    fun onSwingVibrationChanged(enabled: Boolean) = changeAppSettings { it.copy(swingVibration = enabled) }

    fun onAerialImageryChanged(enabled: Boolean) = changeAppSettings { it.copy(aerialImagery = enabled) }

    fun onRecommendClubChanged(enabled: Boolean) = changeAppSettings { it.copy(recommendClub = enabled) }

    fun onPlaysLikeChanged(enabled: Boolean) = changeAppSettings { it.copy(playsLike = enabled) }

    fun onSimulateLocationChanged(enabled: Boolean) = changeAppSettings { it.copy(simulateLocation = enabled) }

    fun onKeepCourseTilesChanged(enabled: Boolean) = changeAppSettings { it.copy(keepCourseTiles = enabled) }

    /** Turning it on needs Health Connect permission, which the screen asks for first, so this is called once it's granted. */
    fun onRecordExerciseChanged(enabled: Boolean) = changeAppSettings { it.copy(recordExercise = enabled) }

    fun onRecordSwingDataChanged(enabled: Boolean) = changeAppSettings { it.copy(recordSwingData = enabled) }

    fun onRecordAllSensorsChanged(enabled: Boolean) = changeAppSettings { it.copy(recordAllSensors = enabled) }

    /** Saves the change, then tells the watch. The settings go even while the watch is off, so it has them when it's turned on. */
    private fun changeAppSettings(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = change(appSettings.settings.first())
            appSettings.save(updated)
            runCatching { watchSync.sendSettings(updated.forWatch) }
        }
    }
}
