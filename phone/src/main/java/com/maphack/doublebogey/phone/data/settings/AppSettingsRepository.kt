package com.maphack.doublebogey.phone.data.settings

import com.maphack.doublebogey.phone.BuildConfig
import com.maphack.doublebogey.shared.handicap.Handicap
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.settings.WatchSettings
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
    /** False when the server has turned the Esri imagery flag off. Not saved. Settings then has no imagery switch, and imagery is off whatever [aerialImagery] says. */
    val imageryAllowed: Boolean = true,
    /** Show the club the app recommends for the distance to the pin, on the round screen and on the watch. */
    val recommendClub: Boolean = true,
    /** Count the climb or drop to the pin when recommending a club, and how far past shots went on a slope. */
    val playsLike: Boolean = true,
    /** Fetch the wind over the course and show it on the round screen and the watch. It's a weather model's reading for the area, not the wind at the hole. */
    val showWind: Boolean = true,
    /** False when the server has turned the plays like flag off. Not saved. Settings then has no plays like switch, and it is off whatever [playsLike] says. */
    val playsLikeAllowed: Boolean = true,
    /** Pinch the watch's hole map to zoom. */
    val watchPinchZoom: Boolean = true,
    /** Press and hold the watch's hole map, then drag, to move it. */
    val watchPanMap: Boolean = true,
    /** Tap the watch's hole map to measure to a spot. */
    val watchTapToMeasure: Boolean = false,
    /** Keep the watch screen on for the whole round. */
    val keepWatchScreenOn: Boolean = false,
    /** Show distances in meters on the phone and the watch. */
    val useMeters: Boolean = false,
    /** Mark the shots already taken on the phone's hole map. */
    val showShotMarkers: Boolean = true,
    /** Mark them on the watch's hole map too. Only counts while [showShotMarkers] is on. */
    val showShotMarkersOnWatch: Boolean = true,
    /** The watch's hole map goes back to its usual view after a few seconds without a touch. */
    val watchMapAutoReturn: Boolean = true,
    /** Show the map that leads to the next tee, on the phone and the watch. */
    val showWalkToTee: Boolean = true,
    /** Lead the walk to the next tee along the course's cart paths and walking paths, on the phone and the watch, when the course maps them. */
    val walkOnPaths: Boolean = true,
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
    /** The most strokes over par a hole counts for when working out an adjusted score and the handicap. Any higher score can still be entered. */
    val maxScoreOverPar: Int = Handicap.DEFAULT_MAX_OVER_PAR,
    /** Record each round as a golf exercise: the watch measures it, and the phone writes it to Health Connect. */
    val recordExercise: Boolean = false,
) {
    /** Whether the aerial images are used: the player's switch, and the server's flag. Read this, not [aerialImagery], to decide whether to fetch or draw them. */
    val useImagery: Boolean get() = aerialImagery && imageryAllowed

    /** Whether plays like is used: the player's switch, and the server's flag. Read this, not [playsLike], to decide how to recommend a club. */
    val usePlaysLike: Boolean get() = playsLike && playsLikeAllowed

    /** What the watch follows. */
    val forWatch: WatchSettings get() = WatchSettings(rateHits = rateHits, autoShotTracking = autoShotTracking, swingSensitivity = if (BuildConfig.DEBUG) swingSensitivity else 0, swingVibration = swingVibration, recordSwingData = BuildConfig.DEBUG && recordSwingData, recordAllSensors = BuildConfig.DEBUG && recordAllSensors, simulateLocation = BuildConfig.DEBUG && simulateLocation, aerialImagery = useImagery, recommendClub = recommendClub, playsLike = usePlaysLike, showWind = showWind, keepScreenOn = keepWatchScreenOn, useMeters = useMeters, showShotMarkers = showShotMarkers && showShotMarkersOnWatch, mapAutoReturn = watchMapAutoReturn, showWalkToTee = showWalkToTee, walkOnPaths = walkOnPaths, pinchZoom = watchPinchZoom, panMap = watchPanMap, tapToMeasure = watchTapToMeasure, recordExercise = recordExercise, tuning = if (BuildConfig.DEBUG) tuning else TrackingTuning())
}

interface AppSettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun save(settings: AppSettings)
}
