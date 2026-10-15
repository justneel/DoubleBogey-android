package com.justneel.golfrangefinder.phone.data.settings

import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.shared.settings.TrackingTuning
import com.justneel.golfrangefinder.shared.settings.WatchSettings
import kotlinx.coroutines.flow.Flow

/** The choices on the Settings screen. */
data class AppSettings(
    /** Send rounds to the watch and open its app when a round starts. */
    val watchEnabled: Boolean = true,
    /** Ask for a thumbs up or down after each shot. */
    val rateHits: Boolean = true,
    /** Detect swings on the watch and ask for a club. Off, shots are added by hand. */
    val autoShotTracking: Boolean = true,
    /** Buzz the watch when it detects a swing. */
    val swingVibration: Boolean = true,
    /** Download the aerial map images from Esri, and send them to the watch. Off, the maps are drawn from the hole's shapes alone, and nothing is fetched. */
    val aerialImagery: Boolean = true,
    /** Show the club the app recommends for the distance to the pin, on the round screen and on the watch. */
    val recommendClub: Boolean = true,
    /** Count the climb or drop to the pin when recommending a club, and how far past shots went on a slope. */
    val playsLike: Boolean = true,
    /** Debug builds only: use a virtual player instead of the GPS, moved with the arrows on the round screen. */
    val simulateLocation: Boolean = false,
    /** Debug builds only: keep the last course's map tiles after its round, so testing doesn't download them again. */
    val keepCourseTiles: Boolean = true,
    /** Debug builds only: have the watch record its motion around each swing and send it here, for tuning swing detection. */
    val recordSwingData: Boolean = false,
    /** Debug builds only: have the watch append every sensor reading to a log that is kept, for analysis later. */
    val recordAllSensors: Boolean = false,
    /** Debug builds only: how easily the watch detects a swing. See [WatchSettings.swingSensitivity]. */
    val swingSensitivity: Int = 0,
    /** Debug builds only: the limits that decide when a detected swing counts or is dropped. See [TrackingTuning]. */
    val tuning: TrackingTuning = TrackingTuning(),
    /** Record each round as a golf exercise: the watch measures it, and the phone writes it to Health Connect. */
    val recordExercise: Boolean = false,
) {
    /** What the watch follows. */
    val forWatch: WatchSettings get() = WatchSettings(rateHits = rateHits, autoShotTracking = autoShotTracking, swingSensitivity = if (BuildConfig.DEBUG) swingSensitivity else 0, swingVibration = swingVibration, recordSwingData = BuildConfig.DEBUG && recordSwingData, recordAllSensors = BuildConfig.DEBUG && recordAllSensors, simulateLocation = BuildConfig.DEBUG && simulateLocation, aerialImagery = aerialImagery, recommendClub = recommendClub, playsLike = playsLike, recordExercise = recordExercise, tuning = if (BuildConfig.DEBUG) tuning else TrackingTuning())
}

interface AppSettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun save(settings: AppSettings)
}
