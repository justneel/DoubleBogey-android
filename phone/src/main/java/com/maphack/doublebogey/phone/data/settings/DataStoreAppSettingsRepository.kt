package com.maphack.doublebogey.phone.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.maphack.doublebogey.shared.flags.FeatureFlags
import com.maphack.doublebogey.shared.flags.Flags
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.settings.TrackingTuning
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import javax.inject.Inject

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

class DataStoreAppSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val flags: FeatureFlags,
) : AppSettingsRepository {
    private val watchEnabledKey = booleanPreferencesKey("watch_enabled")
    private val rateHitsKey = booleanPreferencesKey("rate_hits")
    private val swingVibrationKey = booleanPreferencesKey("swing_vibration")
    private val aerialImageryKey = booleanPreferencesKey("aerial_imagery")
    private val simulateLocationKey = booleanPreferencesKey("simulate_location")
    private val keepCourseTilesKey = booleanPreferencesKey("keep_course_tiles")
    private val recordSwingDataKey = booleanPreferencesKey("record_swing_data")
    private val recordAllSensorsKey = booleanPreferencesKey("record_all_sensors")
    private val recommendClubKey = booleanPreferencesKey("recommend_club")
    private val playsLikeKey = booleanPreferencesKey("plays_like")
    private val showWindKey = booleanPreferencesKey("show_wind")
    private val watchPinchZoomKey = booleanPreferencesKey("watch_pinch_zoom")
    private val watchPanMapKey = booleanPreferencesKey("watch_pan_map")
    private val watchTapToMeasureKey = booleanPreferencesKey("watch_tap_to_measure")
    private val keepWatchScreenOnKey = booleanPreferencesKey("keep_watch_screen_on")
    private val useMetersKey = booleanPreferencesKey("use_meters")
    private val showShotMarkersKey = booleanPreferencesKey("show_shot_markers")
    private val showShotMarkersOnWatchKey = booleanPreferencesKey("show_shot_markers_on_watch")
    private val watchMapAutoReturnKey = booleanPreferencesKey("watch_map_auto_return")
    private val showWalkToTeeKey = booleanPreferencesKey("show_walk_to_tee")
    private val walkOnPathsKey = booleanPreferencesKey("walk_on_paths")
    private val autoShotTrackingKey = booleanPreferencesKey("auto_shot_tracking")
    private val swingSensitivityKey = intPreferencesKey("swing_sensitivity")
    private val recordExerciseKey = booleanPreferencesKey("record_exercise")
    private val maxScoreOverParKey = intPreferencesKey("max_score_over_par")
    private val tuningKey = stringPreferencesKey("tracking_tuning")

    // The flags are read each time the settings are, and again whenever the rules change.
    override val settings: Flow<AppSettings> = combine(context.appSettingsDataStore.data, flags.revision) { prefs, _ ->
        AppSettings(
            imageryAllowed = flags.isEnabled(Flags.EsriImagery),
            playsLikeAllowed = flags.isEnabled(Flags.PlaysLike),
            watchEnabled = prefs[watchEnabledKey] ?: true,
            rateHits = prefs[rateHitsKey] ?: true,
            autoShotTracking = prefs[autoShotTrackingKey] ?: true,
            swingSensitivity = prefs[swingSensitivityKey] ?: 0,
            swingVibration = prefs[swingVibrationKey] ?: true,
            aerialImagery = prefs[aerialImageryKey] ?: true,
            recommendClub = prefs[recommendClubKey] ?: true,
            playsLike = prefs[playsLikeKey] ?: true,
            showWind = prefs[showWindKey] ?: true,
            watchPinchZoom = prefs[watchPinchZoomKey] ?: true,
            watchPanMap = prefs[watchPanMapKey] ?: true,
            watchTapToMeasure = prefs[watchTapToMeasureKey] ?: false,
            keepWatchScreenOn = prefs[keepWatchScreenOnKey] ?: false,
            useMeters = prefs[useMetersKey] ?: false,
            showShotMarkers = prefs[showShotMarkersKey] ?: true,
            showShotMarkersOnWatch = prefs[showShotMarkersOnWatchKey] ?: true,
            watchMapAutoReturn = prefs[watchMapAutoReturnKey] ?: true,
            showWalkToTee = prefs[showWalkToTeeKey] ?: true,
            walkOnPaths = prefs[walkOnPathsKey] ?: true,
            simulateLocation = prefs[simulateLocationKey] ?: false,
            keepCourseTiles = prefs[keepCourseTilesKey] ?: true,
            recordSwingData = prefs[recordSwingDataKey] ?: false,
            recordAllSensors = prefs[recordAllSensorsKey] ?: false,
            recordExercise = prefs[recordExerciseKey] ?: false,
            maxScoreOverPar = (prefs[maxScoreOverParKey] ?: Handicap.DEFAULT_MAX_OVER_PAR).coerceIn(Handicap.MIN_MAX_OVER_PAR, Handicap.MAX_MAX_OVER_PAR),
            tuning = prefs[tuningKey]?.let { runCatching { Json.decodeFromString(TrackingTuning.serializer(), it) }.getOrNull() } ?: TrackingTuning(),
        )
    }

    override suspend fun save(settings: AppSettings) {
        context.appSettingsDataStore.edit {
            it[watchEnabledKey] = settings.watchEnabled
            it[rateHitsKey] = settings.rateHits
            it[autoShotTrackingKey] = settings.autoShotTracking
            it[swingSensitivityKey] = settings.swingSensitivity
            it[swingVibrationKey] = settings.swingVibration
            it[aerialImageryKey] = settings.aerialImagery
            it[recommendClubKey] = settings.recommendClub
            it[playsLikeKey] = settings.playsLike
            it[showWindKey] = settings.showWind
            it[watchPinchZoomKey] = settings.watchPinchZoom
            it[watchPanMapKey] = settings.watchPanMap
            it[watchTapToMeasureKey] = settings.watchTapToMeasure
            it[keepWatchScreenOnKey] = settings.keepWatchScreenOn
            it[useMetersKey] = settings.useMeters
            it[showShotMarkersKey] = settings.showShotMarkers
            it[showShotMarkersOnWatchKey] = settings.showShotMarkersOnWatch
            it[watchMapAutoReturnKey] = settings.watchMapAutoReturn
            it[showWalkToTeeKey] = settings.showWalkToTee
            it[walkOnPathsKey] = settings.walkOnPaths
            it[simulateLocationKey] = settings.simulateLocation
            it[keepCourseTilesKey] = settings.keepCourseTiles
            it[recordSwingDataKey] = settings.recordSwingData
            it[recordAllSensorsKey] = settings.recordAllSensors
            it[recordExerciseKey] = settings.recordExercise
            it[maxScoreOverParKey] = settings.maxScoreOverPar
            it[tuningKey] = Json.encodeToString(TrackingTuning.serializer(), settings.tuning)
        }
    }
}
