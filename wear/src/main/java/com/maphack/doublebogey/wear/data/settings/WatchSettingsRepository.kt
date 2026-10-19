package com.maphack.doublebogey.wear.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.debug.SensorLog
import com.maphack.doublebogey.wear.debug.SwingRecorder
import com.maphack.doublebogey.wear.haptics.Haptics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** The phone settings the watch follows. The defaults apply until the phone sends them. */
interface WatchSettingsRepository {
    val settings: Flow<WatchSettings>
    suspend fun save(settings: WatchSettings)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "phone_settings")

class DataStoreWatchSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val haptics: Haptics,
) : WatchSettingsRepository {
    private val rateHitsKey = booleanPreferencesKey("rate_hits")
    private val swingVibrationKey = booleanPreferencesKey("swing_vibration")
    private val autoShotTrackingKey = booleanPreferencesKey("auto_shot_tracking")
    private val swingSensitivityKey = intPreferencesKey("swing_sensitivity")
    private val recordSwingDataKey = booleanPreferencesKey("record_swing_data")
    private val recordAllSensorsKey = booleanPreferencesKey("record_all_sensors")
    private val simulateLocationKey = booleanPreferencesKey("simulate_location")
    private val aerialImageryKey = booleanPreferencesKey("aerial_imagery")
    private val recommendClubKey = booleanPreferencesKey("recommend_club")
    private val playsLikeKey = booleanPreferencesKey("plays_like")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")
    private val useMetersKey = booleanPreferencesKey("use_meters")
    private val showShotMarkersKey = booleanPreferencesKey("show_shot_markers")
    private val mapAutoReturnKey = booleanPreferencesKey("map_auto_return")
    private val showWalkToTeeKey = booleanPreferencesKey("show_walk_to_tee")
    private val pinchZoomKey = booleanPreferencesKey("pinch_zoom")
    private val panMapKey = booleanPreferencesKey("pan_map")
    private val tapToMeasureKey = booleanPreferencesKey("tap_to_measure")
    private val recordExerciseKey = booleanPreferencesKey("record_exercise")
    private val tuningKey = stringPreferencesKey("tracking_tuning")

    override val settings: Flow<WatchSettings> = context.settingsDataStore.data.map { prefs ->
        WatchSettings(rateHits = prefs[rateHitsKey] ?: true, autoShotTracking = prefs[autoShotTrackingKey] ?: true, swingSensitivity = prefs[swingSensitivityKey] ?: 0, swingVibration = prefs[swingVibrationKey] ?: true, recordSwingData = prefs[recordSwingDataKey] ?: false,
            recordAllSensors = prefs[recordAllSensorsKey] ?: false,
            // A debug build simulates until the phone says otherwise. A release build never does.
            simulateLocation = prefs[simulateLocationKey] ?: BuildConfig.SIMULATE_SENSORS,
            aerialImagery = prefs[aerialImageryKey] ?: true,
            recommendClub = prefs[recommendClubKey] ?: true,
            playsLike = prefs[playsLikeKey] ?: true,
            keepScreenOn = prefs[keepScreenOnKey] ?: false,
            useMeters = prefs[useMetersKey] ?: false,
            showShotMarkers = prefs[showShotMarkersKey] ?: true,
            mapAutoReturn = prefs[mapAutoReturnKey] ?: true,
            showWalkToTee = prefs[showWalkToTeeKey] ?: true,
            pinchZoom = prefs[pinchZoomKey] ?: true,
            panMap = prefs[panMapKey] ?: true,
            tapToMeasure = prefs[tapToMeasureKey] ?: false,
            recordExercise = prefs[recordExerciseKey] ?: false,
            tuning = prefs[tuningKey]?.let { runCatching { Json.decodeFromString(TrackingTuning.serializer(), it) }.getOrNull() } ?: TrackingTuning(),
        )
    }.onEach { applyHaptics(it) }

    private fun applyHaptics(settings: WatchSettings) {
        haptics.swingVibration = settings.swingVibration
        haptics.savedVibration = settings.tuning.buzzWhenSaved
        haptics.buzzOnEveryDetection = settings.tuning.buzzOnEveryDetection
    }

    override suspend fun save(settings: WatchSettings) {
        SwingRecorder.enabled = settings.recordSwingData
        SensorLog.enabled = settings.recordAllSensors
        applyHaptics(settings)
        context.settingsDataStore.edit {
            it[rateHitsKey] = settings.rateHits
            it[autoShotTrackingKey] = settings.autoShotTracking
            it[swingSensitivityKey] = settings.swingSensitivity
            it[swingVibrationKey] = settings.swingVibration
            it[recordSwingDataKey] = settings.recordSwingData
            it[recordAllSensorsKey] = settings.recordAllSensors
            it[simulateLocationKey] = settings.simulateLocation
            it[aerialImageryKey] = settings.aerialImagery
            it[recommendClubKey] = settings.recommendClub
            it[playsLikeKey] = settings.playsLike
            it[keepScreenOnKey] = settings.keepScreenOn
            it[useMetersKey] = settings.useMeters
            it[showShotMarkersKey] = settings.showShotMarkers
            it[mapAutoReturnKey] = settings.mapAutoReturn
            it[showWalkToTeeKey] = settings.showWalkToTee
            it[pinchZoomKey] = settings.pinchZoom
            it[panMapKey] = settings.panMap
            it[tapToMeasureKey] = settings.tapToMeasure
            it[recordExerciseKey] = settings.recordExercise
            it[tuningKey] = Json.encodeToString(TrackingTuning.serializer(), settings.tuning)
        }
    }
}
