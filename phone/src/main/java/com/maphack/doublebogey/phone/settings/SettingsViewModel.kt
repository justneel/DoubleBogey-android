package com.maphack.doublebogey.phone.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.Async
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.Loading
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.Uninitialized
import com.maphack.doublebogey.phone.BuildConfig
import com.maphack.doublebogey.phone.data.flags.FlagConfigRepository
import com.maphack.doublebogey.phone.data.server.ServerSettings
import com.maphack.doublebogey.phone.data.server.ServerSettingsRepository
import com.maphack.doublebogey.phone.data.health.ExerciseWriter
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.shared.api.GolfApiClient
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
    /** False when the server has turned imagery off. Settings then doesn't show the switch at all. */
    val imageryAllowed: Boolean = true,
    /** Show the club recommended for the distance to the pin. */
    val recommendClub: Boolean = true,
    /** Count the climb or drop to the pin in the recommended club. */
    val playsLike: Boolean = true,
    val showWind: Boolean = true,
    /** False when the server has turned plays like off. Settings then doesn't show the switch at all. */
    val playsLikeAllowed: Boolean = true,
    /** Pinch the watch's hole map to zoom. */
    val watchPinchZoom: Boolean = true,
    /** Press and hold the watch's hole map, then drag, to move it. */
    val watchPanMap: Boolean = true,
    /** Tap the watch's hole map to measure to a spot. */
    val watchTapToMeasure: Boolean = false,
    /** Keep the watch screen on for the whole round. */
    val keepWatchScreenOn: Boolean = false,
    /** Show distances in meters. */
    val useMeters: Boolean = false,
    /** Mark the shots already taken on the phone's hole map. */
    val showShotMarkers: Boolean = true,
    /** Mark them on the watch's hole map too. */
    val showShotMarkersOnWatch: Boolean = true,
    /** The watch's hole map goes back to its usual view after a few seconds without a touch. */
    val watchMapAutoReturn: Boolean = true,
    /** Show the map that leads to the next tee. */
    val showWalkToTee: Boolean = true,
    /** Lead the walk to the next tee along the course's paths. */
    val walkOnPaths: Boolean = true,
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
    /** The most strokes over par a hole counts for in an adjusted score and the handicap. */
    val maxScoreOverPar: Int = Handicap.DEFAULT_MAX_OVER_PAR,
    /** Record rounds as a golf exercise in Health Connect. */
    val recordExercise: Boolean = false,
    /** False when Health Connect isn't installed or needs an update, so the switch can't be turned on. */
    val healthAvailable: Boolean = true,
    /** This install's random ID. A tester gives it to the person who sets the flags, to be let into a feature early. */
    val installId: String = "",
    /** The debug switches are for debug builds only. */
    val showDebug: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettingsRepository,
    private val watchSync: WatchSync,
    private val exerciseWriter: ExerciseWriter,
    flagConfig: FlagConfigRepository,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(SettingsViewState(showDebug = BuildConfig.DEBUG, healthAvailable = exerciseWriter.isAvailable()))
    val uiState: StateFlow<SettingsViewState> = uiStateFlow.asStateFlow()

    init {
        appSettings.settings
            .onEach { settings -> uiStateFlow.update { it.copy(watchEnabled = settings.watchEnabled, rateHits = settings.rateHits, autoShotTracking = settings.autoShotTracking, swingSensitivity = settings.swingSensitivity, tuning = settings.tuning, swingVibration = settings.swingVibration, aerialImagery = settings.aerialImagery, imageryAllowed = settings.imageryAllowed, recommendClub = settings.recommendClub, playsLike = settings.playsLike, playsLikeAllowed = settings.playsLikeAllowed, showWind = settings.showWind, watchPinchZoom = settings.watchPinchZoom, watchPanMap = settings.watchPanMap, watchTapToMeasure = settings.watchTapToMeasure, keepWatchScreenOn = settings.keepWatchScreenOn, useMeters = settings.useMeters, showShotMarkers = settings.showShotMarkers, showShotMarkersOnWatch = settings.showShotMarkersOnWatch, watchMapAutoReturn = settings.watchMapAutoReturn, showWalkToTee = settings.showWalkToTee, walkOnPaths = settings.walkOnPaths, simulateLocation = settings.simulateLocation, keepCourseTiles = settings.keepCourseTiles, recordSwingData = settings.recordSwingData, recordAllSensors = settings.recordAllSensors, recordExercise = settings.recordExercise, maxScoreOverPar = settings.maxScoreOverPar) } }
            .launchIn(viewModelScope)
        flagConfig.config
            .onEach { config -> uiStateFlow.update { it.copy(installId = config.installId) } }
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

    /** Changes one of the on/off choices in the tracking limits. */
    fun onTuningChanged(change: (TrackingTuning) -> TrackingTuning) = changeAppSettings { it.copy(tuning = change(it.tuning)) }

    fun onTuningReset() = changeAppSettings { it.copy(tuning = TrackingTuning()) }

    fun onSwingVibrationChanged(enabled: Boolean) = changeAppSettings { it.copy(swingVibration = enabled) }

    fun onAerialImageryChanged(enabled: Boolean) = changeAppSettings { it.copy(aerialImagery = enabled) }

    fun onRecommendClubChanged(enabled: Boolean) = changeAppSettings { it.copy(recommendClub = enabled) }

    fun onPlaysLikeChanged(enabled: Boolean) = changeAppSettings { it.copy(playsLike = enabled) }

    /** Raises (+1) or lowers (-1) the most strokes over par that a hole counts for, within the allowed range. */
    fun onMaxScoreOverParStep(step: Int) = changeAppSettings {
        it.copy(maxScoreOverPar = (it.maxScoreOverPar + step).coerceIn(Handicap.MIN_MAX_OVER_PAR, Handicap.MAX_MAX_OVER_PAR))
    }

    fun onShowWindChanged(enabled: Boolean) = changeAppSettings { it.copy(showWind = enabled) }

    fun onWatchPinchZoomChanged(enabled: Boolean) = changeAppSettings { it.copy(watchPinchZoom = enabled) }

    fun onWatchPanMapChanged(enabled: Boolean) = changeAppSettings { it.copy(watchPanMap = enabled) }

    fun onWatchTapToMeasureChanged(enabled: Boolean) = changeAppSettings { it.copy(watchTapToMeasure = enabled) }

    fun onKeepWatchScreenOnChanged(enabled: Boolean) = changeAppSettings { it.copy(keepWatchScreenOn = enabled) }

    fun onUseMetersChanged(enabled: Boolean) = changeAppSettings { it.copy(useMeters = enabled) }

    fun onShowShotMarkersChanged(enabled: Boolean) = changeAppSettings { it.copy(showShotMarkers = enabled) }

    fun onShowShotMarkersOnWatchChanged(enabled: Boolean) = changeAppSettings { it.copy(showShotMarkersOnWatch = enabled) }

    fun onWatchMapAutoReturnChanged(enabled: Boolean) = changeAppSettings { it.copy(watchMapAutoReturn = enabled) }

    fun onShowWalkToTeeChanged(enabled: Boolean) = changeAppSettings { it.copy(showWalkToTee = enabled) }

    fun onWalkOnPathsChanged(enabled: Boolean) = changeAppSettings { it.copy(walkOnPaths = enabled) }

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
