package com.justneel.golfrangefinder.phone.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.justneel.golfrangefinder.shared.settings.TrackingTuning
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

class DataStoreAppSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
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
    private val autoShotTrackingKey = booleanPreferencesKey("auto_shot_tracking")
    private val swingSensitivityKey = intPreferencesKey("swing_sensitivity")
    private val recordExerciseKey = booleanPreferencesKey("record_exercise")
    private val tuningKey = stringPreferencesKey("tracking_tuning")

    override val settings: Flow<AppSettings> = context.appSettingsDataStore.data.map { prefs ->
        AppSettings(
            watchEnabled = prefs[watchEnabledKey] ?: true,
            rateHits = prefs[rateHitsKey] ?: true,
            autoShotTracking = prefs[autoShotTrackingKey] ?: true,
            swingSensitivity = prefs[swingSensitivityKey] ?: 0,
            swingVibration = prefs[swingVibrationKey] ?: true,
            aerialImagery = prefs[aerialImageryKey] ?: true,
            recommendClub = prefs[recommendClubKey] ?: true,
            playsLike = prefs[playsLikeKey] ?: true,
            simulateLocation = prefs[simulateLocationKey] ?: false,
            keepCourseTiles = prefs[keepCourseTilesKey] ?: true,
            recordSwingData = prefs[recordSwingDataKey] ?: false,
            recordAllSensors = prefs[recordAllSensorsKey] ?: false,
            recordExercise = prefs[recordExerciseKey] ?: false,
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
            it[simulateLocationKey] = settings.simulateLocation
            it[keepCourseTilesKey] = settings.keepCourseTiles
            it[recordSwingDataKey] = settings.recordSwingData
            it[recordAllSensorsKey] = settings.recordAllSensors
            it[recordExerciseKey] = settings.recordExercise
            it[tuningKey] = Json.encodeToString(TrackingTuning.serializer(), settings.tuning)
        }
    }
}
