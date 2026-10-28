package com.maphack.doublebogey.wear.round

import android.hardware.GeomagneticField
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.holemap.ShotMarker
import com.maphack.doublebogey.holemap.shotDot
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.geo.CourseOverGround
import com.maphack.doublebogey.shared.geo.FacingTracker
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.scene.HoleScene
import com.maphack.doublebogey.holemap.MapMeasure
import com.maphack.doublebogey.shared.imagery.OVERVIEW_IMAGERY_REF
import com.maphack.doublebogey.shared.round.HoleTracker
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.LiveRound
import com.maphack.doublebogey.shared.round.PendingSwing
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.round.ClubDistances
import com.maphack.doublebogey.shared.round.ClubStats
import com.maphack.doublebogey.shared.round.ClubRecommendation
import com.maphack.doublebogey.shared.round.ClubSuggester
import com.maphack.doublebogey.shared.round.PlaysLike
import com.maphack.doublebogey.shared.round.RoundState
import com.maphack.doublebogey.shared.round.ShotRating
import com.maphack.doublebogey.shared.route.WalkPathFinder
import com.maphack.doublebogey.shared.scene.WalkLayout
import com.maphack.doublebogey.shared.scene.HoleLayout
import com.maphack.doublebogey.shared.scene.SceneFrame
import com.maphack.doublebogey.wear.BuildConfig
import com.maphack.doublebogey.wear.Routes
import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.DebugUi
import com.maphack.doublebogey.wear.debug.SwingRecorder
import com.maphack.doublebogey.wear.data.heading.HeadingSource
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.wear.data.weather.WindRepository
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.shared.weather.WindKind
import com.maphack.doublebogey.wear.data.sim.SimulationController
import com.maphack.doublebogey.wear.data.sim.SimulationMode
import com.maphack.doublebogey.wear.round.session.RoundSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns the round in [RoundSession] into what the round screens show. It also holds the parts of a round
 * that only matter to the screen: which step of confirming a shot is showing, and the compass heading.
 */
@HiltViewModel
class RoundViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val session: RoundSession,
    private val clubBagRepository: ClubBagRepository,
    private val clubDistancesRepository: ClubDistancesRepository,
    private val headingSource: HeadingSource,
    private val simulation: SimulationController,
    private val imageryRepository: ImageryRepository,
    private val settingsRepository: WatchSettingsRepository,
    private val simulationMode: SimulationMode,
    private val windRepository: WindRepository,
) : ViewModel() {

    private val courseId: Long = checkNotNull(savedStateHandle[Routes.ARG_COURSE_ID])
    private val startingHole: Int = savedStateHandle[Routes.ARG_STARTING_HOLE] ?: 1

    private val uiStateFlow = MutableStateFlow(RoundViewState())
    val uiState: StateFlow<RoundViewState> = uiStateFlow.asStateFlow()

    private var bag: ClubBag = ClubBag.Default
    private var stats: Map<String, ClubStats> = emptyMap()
    private var confirmStep = ConfirmStep.Club
    /** A shot the player is adding by hand. It lives here until they pick its club, so the round doesn't change before then. */
    private var manualSwing: PendingSwing? = null
    private var selectedClubId: String? = null
    private var selectedSwingId: String? = null
    /** The swing the confirmation on screen is for, so a newer swing starts it over. */
    private var confirmingSwing: Long? = null
    private var lastHoleRef: Int? = null
    /** A spot the player tapped to measure to, and the hole it was tapped on. */
    private var target: LatLng? = null
    private var targetHoleRef: Int? = null
    private var backdropFor: Long? = null
    private var rateHits = true
    private var recommendClub = true
    private var playsLike = true
    private var showWind = true
    private var wind: Wind? = null
    private var tuning = TrackingTuning()
    private var distances = ClubDistances()
    private var aerialImagery = true
    private var pinchZoom = true
    private var unit = DistanceUnit.Yards
    private var keepScreenOn = false
    private var showShotMarkers = true
    private var mapAutoReturn = true
    private var showWalkToTee = true
    private var walkOnPaths = true
    private val walkPathFinder = WalkPathFinder()
    private var panMap = true
    private var tapToMeasure = false

    /** The compass heading, in degrees clockwise from magnetic north. Null until the compass reports one. */
    private var magneticHeading: Float? = null
    /** The holes whose images are on screen, so they're loaded again only when the hole changes or its image arrives. */
    private var imageryFor: Triple<Long, Int, Int?>? = null

    init {
        DebugUi.provide("roundViewModel") { debugState() }
        viewModelScope.launch {
            bag = clubBagRepository.bag.first()
            // The phone sends the bag again when its player edits it, such as adding a swing to a club, so a round already on the
            // screen follows it.
            clubBagRepository.bag.drop(1).onEach {
                DebugLog.log("Watch bag") { "the bag changed: ${it.clubs.size} clubs, ${it.clubs.sumOf { club -> club.swings.size }} swings" }
                bag = it
                publish()
            }.launchIn(this)
            distances = clubDistancesRepository.distances.first()
            stats = distances.forSetting(playsLike)
            beginOrResume()
            session.state.onEach { publish() }.launchIn(this)
            uiStateFlow.onEach { logScreen(it) }.launchIn(this)
            // The phone sends new distances after each round it saves or deletes.
            clubDistancesRepository.distances.drop(1).onEach {
                distances = it
                stats = it.forSetting(playsLike)
                publish()
            }.launchIn(this)
            windRepository.wind.onEach { wind = it; publish() }.launchIn(this)
            settingsRepository.settings.onEach {
                if (showWind != it.showWind) {
                    showWind = it.showWind
                    publish()
                }
                rateHits = it.rateHits
                tuning = it.tuning
                if (recommendClub != it.recommendClub || playsLike != it.playsLike) {
                    recommendClub = it.recommendClub
                    playsLike = it.playsLike
                    stats = distances.forSetting(playsLike)
                    publish()
                }
                SwingRecorder.enabled = it.recordSwingData
                if (pinchZoom != it.pinchZoom || panMap != it.panMap || tapToMeasure != it.tapToMeasure ||
                    unit != DistanceUnit.of(it.useMeters) || keepScreenOn != it.keepScreenOn || showShotMarkers != it.showShotMarkers ||
                    mapAutoReturn != it.mapAutoReturn || showWalkToTee != it.showWalkToTee || walkOnPaths != it.walkOnPaths
                ) {
                    unit = DistanceUnit.of(it.useMeters)
                    keepScreenOn = it.keepScreenOn
                    showShotMarkers = it.showShotMarkers
                    mapAutoReturn = it.mapAutoReturn
                    showWalkToTee = it.showWalkToTee
                    walkOnPaths = it.walkOnPaths
                    pinchZoom = it.pinchZoom
                    panMap = it.panMap
                    tapToMeasure = it.tapToMeasure
                    // A measurement taken before the switch went off doesn't stay on the map.
                    if (!tapToMeasure) target = null
                    publish()
                }
                // Turning images on or off redraws the maps at once, from the images the watch already has or from the shapes.
                if (aerialImagery != it.aerialImagery) {
                    aerialImagery = it.aerialImagery
                    imageryFor = null
                    backdropFor = null
                    publish()
                }
            }.launchIn(this)
            // The images arrive after the round starts. When the one on screen, or the next, arrives, draw it.
            imageryRepository.saved.onEach { (courseId, holeRef) ->
                // The image of the whole course arrives after the round starts. Load it again when it does.
                if (holeRef == OVERVIEW_IMAGERY_REF && courseId == backdropFor) {
                    backdropFor = null
                    publish()
                }
                val shown = imageryFor
                if (shown != null && shown.first == courseId && (holeRef == shown.second || holeRef == shown.third)) {
                    imageryFor = null
                    publish()
                }
            }.launchIn(this)
            headingSource.headingDegrees().onEach { onHeading(it) }.launchIn(this)
        }
    }

    /** Starts the round the player chose, unless one is already running (for example, after the screen turned off). */
    private suspend fun beginOrResume() {
        when {
            session.state.value.round != null -> session.ensureTracking()
            startingHole == Routes.RESUME_ROUND -> if (!session.resume()) {
                uiStateFlow.value = uiStateFlow.value.copy(loading = false, error = "No round to resume")
            }
            else -> session.start(courseId, startingHole)
        }
        if (simulationMode.enabled.value) {
            session.state.first { it.round != null }.round?.let { if (simulation.position.value == null) simulation.teleport(session.state.value.tracking.position ?: it.currentHole.tee) }
        }
    }

    // --- Confirming a shot ---

    /**
     * Moves on to the swing, for a club with swings, and then to rating the hit. When the phone's Settings turn rating off, the last
     * step is a screen that shows the club and asks to save the shot as a good hit, so a mis-hit can still be caught.
     */
    /** Logs something the player did, with what the screen showed at the time. */
    private fun tapped(what: String) = DebugLog.log("Watch UI") { "player: $what | ${uiStateFlow.value.screenSummary}" }

    private var lastLoggedSummary: String? = null

    /** Logs what the map page shows whenever it changes, so the log can say why a button was or wasn't on screen. */
    private fun logScreen(state: RoundViewState) {
        val summary = state.screenSummary
        if (summary == lastLoggedSummary) return
        lastLoggedSummary = summary
        DebugLog.log("Watch UI") { "screen: $summary" }
    }

    fun onClubSelected(clubId: String) {
        tapped("chose club $clubId")
        selectedSwingId = null
        // A club with swings asks which one before anything else.
        if (bag.find(clubId)?.swings?.isNotEmpty() == true) {
            selectedClubId = clubId
            confirmStep = ConfirmStep.Swing
            // Choosing the swing takes as long as it takes. The 30 seconds to choose a club start over if the player goes back.
            session.holdConfirmation(true)
            publish()
            return
        }
        selectedClubId = clubId
        confirmStep = ConfirmStep.Rating
        // Rating the hit takes as long as it takes. The 30 seconds to choose a club start over if the player goes back.
        session.holdConfirmation(true)
        publish()
    }

    /** Picks how the club was swung. Null is a full swing. Then the hit is rated, or, with rating off, the shot is confirmed. */
    fun onSwingSelected(swingId: String?) {
        tapped("chose swing ${swingId ?: "full"}")
        selectedSwingId = swingId
        confirmStep = ConfirmStep.Rating
        publish()
    }

    fun onShotRated(rating: ShotRating) {
        tapped("rated the hit $rating")
        val clubId = selectedClubId ?: return
        confirm(clubId, rating, selectedSwingId)
    }

    /** Adds the shot the player picked a club for: the one added by hand, or else the oldest swing waiting. */
    private fun confirm(clubId: String, rating: ShotRating, swingId: String?) {
        val manual = manualSwing
        // The player's answer tells the swing detector what really happened: record the motion with that label.
        SwingRecorder.label(if (manual != null) "missed" else "confirmed", if (manual == null) pendingSwingAt() else null)
        manualSwing = null
        // The shot is placed where the player stands when they choose the club, not where the swing happened.
        if (manual != null) {
            session.addShot(clubId, rating, session.state.value.tracking.position ?: manual.position, manual.timestampMs, swingId)
        } else {
            session.confirmShot(clubId, rating, swingId)
        }
        resetConfirmation()
    }

    /** Backs out of rating to choose the swing again, or of choosing the swing, or of rating a club with no swings, to choose a different club. */
    fun onBackToClubs() {
        tapped("went back to the clubs")
        val hasSwings = bag.find(selectedClubId ?: "")?.swings?.isNotEmpty() == true
        if (confirmStep == ConfirmStep.Rating && hasSwings) {
            confirmStep = ConfirmStep.Swing
            selectedSwingId = null
        } else {
            session.holdConfirmation(false)
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            selectedSwingId = null
        }
        publish()
    }

    fun onNotAShot() {
        tapped("said it was not a shot")
        if (manualSwing == null) SwingRecorder.label("false_positive", pendingSwingAt())
        if (manualSwing != null) manualSwing = null else session.discardPending()
        resetConfirmation()
    }

    /** When the detector reported the swing the player is being asked about. */
    private fun pendingSwingAt(): Long? = session.state.value.tracking.pendingSwings.firstOrNull()?.timestampMs

    /** For a swing the watch missed. The round only changes once the player picks a club. */
    fun onAddShot() {
        tapped("Add shot")
        val position = session.state.value.tracking.position ?: return
        manualSwing = PendingSwing(position, System.currentTimeMillis())
        // A swing detected while the club is being chosen would stack another choice behind this one.
        session.addingShotByHand = true
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        publish()
    }

    private fun resetConfirmation() {
        session.addingShotByHand = false
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        selectedSwingId = null
        publish()
    }

    // --- Green and next hole ---

    fun onMarkOnGreen() {
        tapped("Save score (on the actions page)")
        session.markOnGreen()
    }

    /** The player says they are at the tee, which ends the walk to it. */
    fun onAtTee() {
        tapped("I'm at the tee")
        session.markAtTee()
    }

    /** Saves the hole. [strokeAdjustment] is the shots the player added to, or took off, the ones the watch recorded. */
    fun onPuttsConfirmed(putts: Int, strokeAdjustment: Int? = null, penalties: Int? = null) {
        tapped("saved the hole: $putts putts, shots adjusted by ${strokeAdjustment ?: "untracked"}, ${penalties ?: "kept"} penalties")
        session.finishHole(putts, strokeAdjustment, penalties)
    }

    /** Adds penalty strokes to the hole in play. They show on the map and are scored with the hole. */
    /** The player took a shot that wasn't tracked: it counts as a stroke, with no club or position. */
    fun onAddUntrackedShot() {
        tapped("Add untracked shot")
        session.addUntrackedShot()
    }

    fun onAddPenaltyStrokes(count: Int) {
        tapped("added $count penalty strokes")
        session.addPenaltyStrokes(count)
    }

    /** Makes a later hole the hole in play, for a player who is further along than the round thinks. The holes between stay unscored. */
    fun onGoToHole(holeRef: Int) {
        tapped("chose hole $holeRef from the holes page")
        session.goToHole(holeRef)
    }

    /** Sets the score of an earlier hole, or enters one that was skipped. */
    fun onEditScore(holeRef: Int, shots: Int, putts: Int, penalties: Int? = null) {
        tapped("fixed the score of hole $holeRef: $shots shots, $putts putts")
        session.editHoleScore(holeRef, shots, putts, penalties)
    }

    /** Called once the summary has been shown. */
    fun onSummaryShown() = session.acknowledgeFinished()

    // --- Compass ---

    /** Only the walk to the next tee uses the heading, so other screens aren't redrawn for it. A turn of a few degrees is ignored as sensor noise. */
    private fun onHeading(heading: Float) {
        val previous = magneticHeading
        if (previous != null && abs(Geo.angleDeltaDegrees(previous.toDouble(), heading.toDouble())) < HEADING_NOISE_DEGREES) return
        magneticHeading = heading
        DebugUi.record("compass") { buildJsonObject { put("atMs", System.currentTimeMillis()); put("magneticDegrees", heading) } }
        if (uiStateFlow.value.nextTee != null) {
            publish()
            if (facingTracker.hasPendingTurn) askAgainAfterTurnSettles()
        }
    }

    private var turnCheck: Job? = null

    /** A turn is followed only once it has held still, and a steady compass sends no new readings, so look again when it could have. */
    private fun askAgainAfterTurnSettles() {
        if (turnCheck?.isActive == true) return
        turnCheck = viewModelScope.launch {
            while (true) {
                delay(FacingTracker.STEADY_MS + 100)
                if (uiStateFlow.value.nextTee != null) publish()
                if (!facingTracker.hasPendingTurn) break
            }
        }
    }

    /** The last few seconds of GPS fixes, for the way the player is walking. */
    private val recentFixes = ArrayDeque<CourseOverGround.Fix>()

    private fun trackPosition(position: LatLng?) {
        if (position == null || recentFixes.lastOrNull()?.position == position) return
        val now = System.currentTimeMillis()
        recentFixes.addLast(CourseOverGround.Fix(position, now))
        while (recentFixes.isNotEmpty() && now - recentFixes.first().timestampMs > CourseOverGround.WINDOW_MS) recentFixes.removeFirst()
    }

    private val facingTracker = FacingTracker()

    /**
     * The way the player faces, for a map that turns with them (see [FacingTracker]). While they walk, it's the way they are going,
     * from the GPS track, because the compass points where the top of the watch points, which on a wrist isn't the way they walk.
     * Once they stop, that direction stays in front of them and the compass only says how far they have turned since. The compass
     * points to magnetic north, and maps use true north, so it adds the local declination.
     */
    private fun trueHeading(position: LatLng): Double? {
        val compass = magneticHeading?.let { magnetic ->
            val declination = GeomagneticField(position.lat.toFloat(), position.lon.toFloat(), 0f, System.currentTimeMillis()).declination
            ((magnetic + declination + 360f) % 360f).toDouble()
        }
        return facingTracker.facing(CourseOverGround.bearingDegrees(recentFixes.toList()), compass, System.currentTimeMillis())
    }

    override fun onCleared() {
        DebugUi.remove("roundViewModel")
    }

    // --- State plumbing ---

    /** What this view model holds that isn't in the round, and a summary of what it last drew, for a debug report. */
    private fun debugState(): JsonObject {
        val view = uiStateFlow.value
        return buildJsonObject {
            put("confirmStep", confirmStep.name)
            put("selectedClubId", selectedClubId)
            put("selectedSwingId", selectedSwingId)
            put("confirmingSwingAtMs", confirmingSwing)
            put("manualSwingAtMs", manualSwing?.timestampMs)
            manualSwing?.let { put("manualSwing", buildJsonObject { put("lat", it.position.lat); put("lon", it.position.lon) }) }
            put("lastHoleRef", lastHoleRef)
            put("measureTarget", target?.let { buildJsonObject { put("lat", it.lat); put("lon", it.lon) } } ?: JsonNull)
            put("measureTargetHoleRef", targetHoleRef)
            put("magneticHeading", magneticHeading)
            put("facingWalkedCourse", facingTracker.walkedCourse)
            put("facingCompassWhileWalking", facingTracker.compassWhileWalking)
            put("recentFixesForCourse", recentFixes.size)
            put("rateHits", rateHits)
            put("recommendClub", recommendClub)
            put("playsLike", playsLike)
            put("aerialImagery", aerialImagery)
            put("startingHole", startingHole)
            put("viewState", buildJsonObject {
                put("loading", view.loading)
                put("error", view.error)
                put("roundComplete", view.roundComplete)
                put("holeRef", view.holeRef)
                put("holePar", view.holePar)
                put("holeLengthYards", view.holeLengthYards)
                put("cardYards", view.cardYards)
                put("yardsToPin", view.yardsToPin)
                put("shots", view.shots)
                put("lastShotYards", view.lastShotYards)
                put("onGreen", view.onGreen)
                put("closeToGreen", view.closeToGreen)
                put("canMarkBall", view.canMarkBall)
                put("penaltyStrokes", view.penaltyStrokes)
                put("puttSuggestion", view.puttSuggestion)
                put("recommendedClub", view.recommendedClub)
                put("recommendedPlaysLike", view.recommendedPlaysLike)
                put("hasGpsFix", view.hasGpsFix)
                put("hasScene", view.scene != null)
                put("playerOffFairway", view.scene?.playerOffFairway)
                put("walkingToTee", view.nextTee != null)
                put("yardsToTee", view.nextTee?.scene?.yardsToTee)
                put("hasImagery", view.imagery != null)
                put("hasNextImagery", view.nextImagery != null)
                put("hasBackdrop", view.backdrop != null)
                put("shotMarkers", view.shotMarkers.size)
                put("hasBall", view.ball != null)
                put("hasMeasure", view.measure != null)
                put("confirm", view.confirm?.let {
                    buildJsonObject {
                        put("step", it.step.name)
                        put("suggestedClubId", it.suggestedClubId)
                        put("suggestedSwingId", it.suggestedSwingId)
                        put("selectedClub", it.selectedClub?.id)
                        put("selectedSwing", it.selectedSwing?.id)
                        put("rateHits", it.rateHits)
                        put("pendingCount", it.pendingCount)
                    }
                } ?: JsonNull)
            })
        }
    }

    private fun publish() {
        val sessionState = session.state.value
        val state = sessionState.round
        if (state == null) {
            // With no round, nothing of the last one stays on screen: a round the phone ended closes out whatever the
            // watch was showing, such as the screen that saves a hole, and goes to the summary.
            uiStateFlow.value = RoundViewState(
                loading = sessionState.loading || (sessionState.error == null && sessionState.finishedRoundId == null),
                error = sessionState.error ?: uiStateFlow.value.error,
                finishedRoundId = sessionState.finishedRoundId,
            )
            return
        }
        loadImagery(state)
        // A new hole starts with a clean confirmation.
        if (lastHoleRef != state.currentHole.ref) {
            lastHoleRef = state.currentHole.ref
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            manualSwing = null
            session.addingShotByHand = false
            target = null
        }
        // The swing was dropped or replaced without the player answering (it timed out, they walked away, or a newer swing came):
        // the next one starts at the clubs.
        val waiting = sessionState.tracking.pendingSwings.firstOrNull()?.timestampMs
        if (manualSwing == null && waiting != confirmingSwing) {
            confirmStep = ConfirmStep.Club
            selectedClubId = null
        }
        confirmingSwing = waiting
        val hole = state.currentHole
        val tracking = sessionState.tracking
        val position = tracking.position
        trackPosition(position)
        val confirm = buildConfirmState(state, tracking)
        val recommendation = recommendation(state, tracking)
        // While a swing is being confirmed the map isn't on screen, so a new GPS fix doesn't rebuild it.
        val confirming = confirm != null && uiStateFlow.value.confirm != null && uiStateFlow.value.holeRef == hole.ref
        val scene = if (confirming) uiStateFlow.value.scene else position?.let {
            HoleLayout.build(
                hole, it,
                accuracyMeters = sessionState.accuracyMeters?.toDouble(),
                // Near the green, the map goes back to the hole's own direction instead of turning to face the green, and
                // a shot just behind the player stays on the map.
                holdDirectionNearGreen = true,
                alsoShow = (state.shots.map { shot -> shot.from } + listOfNotNull(tracking.ballAt)).map { spot -> Geo.pullToward(it, spot, SHOT_ROOM_METERS) },
                frame = SceneFrame.Watch,
            )
        }
        val windOnLine = wind?.takeIf { showWind }?.let { current ->
            val aim = hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last()
            val from = position ?: hole.line.first()
            if (Geo.distanceMeters(from, aim) < 1.0) null else current.relativeTo(Geo.bearingDegrees(from, aim))
        }
        uiStateFlow.value = uiStateFlow.value.copy(
            loading = false,
            error = sessionState.error,
            roundComplete = state.complete,
            unit = unit,
            keepScreenOn = keepScreenOn,
            showShotMarkers = showShotMarkers,
            mapAutoReturn = mapAutoReturn,
            pinchZoom = pinchZoom,
            panMap = panMap,
            tapToMeasure = tapToMeasure,
            onGreen = tracking.onGreen,
            holeRef = hole.ref,
            holeLengthYards = hole.lengthYards.roundToInt(),
            holePar = hole.par,
            shots = state.shots.size,
            untrackedShots = state.untrackedShots,
            scene = scene,
            measure = if (confirming) uiStateFlow.value.measure else scene?.let { s -> measureOf(s, hole, tracking.position) },
            cardYards = state.course.cardYards(state.teeId, hole.ref),
            yardsToPin = position?.let { Geo.distanceYards(it, hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last()).roundToInt() },
            ball = scene?.let { s -> tracking.ballAt?.let { s.placement.toScreen(it) } },
            shotMarkers = scene?.let { s -> state.shots.map { shot -> ShotMarker(s.placement.toScreen(shot.from), bag.find(shot.clubId)?.shortName ?: shot.clubId, dot = shotDot(shot.rating, rateHits)) } }.orEmpty(),
            lastShotYards = lastShotYards(state, tracking),
            confirm = confirm,
            puttSuggestion = state.puttSuggestion,
            penaltyStrokes = state.penaltyStrokes,
            windSpeed = windOnLine?.let { wind?.speedText(unit) },
            windKind = windOnLine?.kind,
            windTowardDegrees = windOnLine?.towardDegrees?.toFloat() ?: 0f,
            recommendedClub = recommendation?.choice?.label(maxSwingChars = MAX_SWING_NAME_CHARS),
            recommendedPlaysLike = recommendation?.playsLikeYards?.takeIf { recommendation.adjustmentYards != null },
            nextTee = if (showWalkToTee) buildNextTee(state, tracking, sessionState.accuracyMeters) else null,
            scorecard = scorecardOf(state),
            closeToGreen = tracking.position?.let { hole.distanceToGreenMeters(it) <= CLOSE_TO_GREEN_METERS } == true,
            canMarkBall = canMarkBall(state, tracking),
            hasGpsFix = sessionState.hasGpsFix,
            finishedRoundId = sessionState.finishedRoundId,
        )
    }

    /**
     * How far the last shot went. It's final once the next shot starts. Until then it's the distance from
     * where the player hit to where they stand now, which grows as they walk to the ball.
     */
    private fun lastShotYards(state: RoundState, tracking: HoleTracking): Int? {
        val last = state.shots.lastOrNull() ?: return null
        last.distanceYards?.let { return it }
        val position = tracking.position ?: return null
        return Geo.distanceYards(last.from, position).roundToInt().takeIf { it >= MIN_SHOT_YARDS_TO_SHOW }
    }

    // --- Measuring on the map ---

    /**
     * Puts the measuring target at [position], or takes it away when [position] is null. A tap far from the hole's
     * ground, or well behind the player, isn't a request to measure there, so it's ignored.
     */
    fun onTargetChanged(position: LatLng?) {
        val sessionState = session.state.value
        val round = sessionState.round ?: return
        if (!tapToMeasure) return
        if (position != null) {
            val player = sessionState.tracking.position ?: return
            if (!round.currentHole.isWorthMeasuringTo(player, position)) return
        }
        target = position
        targetHoleRef = round.currentHole.ref
        publish()
    }

    private fun measureOf(scene: HoleScene, hole: Hole, player: LatLng?): MapMeasure? {
        val spot = target?.takeIf { targetHoleRef == hole.ref } ?: return null
        player ?: return null
        val aimSpot = hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last()
        return MapMeasure(
            target = scene.placement.toScreen(spot),
            aim = scene.placement.toScreen(aimSpot),
            yardsFromPlayer = Geo.distanceYards(player, spot).roundToInt(),
            yardsToAim = Geo.distanceYards(spot, aimSpot).roundToInt(),
        )
    }

    /** The player is at the green, the last shot has no end yet, and no swing is waiting after it. */
    private fun canMarkBall(state: RoundState, tracking: HoleTracking): Boolean {
        val position = tracking.position ?: return false
        return !state.complete && state.shots.isNotEmpty() && tracking.pendingSwings.isEmpty() && tracking.ballAt == null &&
            state.currentHole.distanceToGreenMeters(position) <= BALL_BUTTON_METERS
    }

    /** Says the last shot ended where the player stands. */
    fun onBallHere() {
        tapped("Finish tracking (ball is here)")
        session.markBallHere()
    }

    /** Loads the images of the hole being played and the next one, whenever those holes change. */
    private fun loadImagery(state: RoundState) {
        loadBackdrop(state.course.osmId)
        val key = Triple(state.course.osmId, state.currentHole.ref, state.nextHole?.ref)
        if (imageryFor == key) return
        imageryFor = key
        viewModelScope.launch {
            val current = if (aerialImagery) imageryRepository.forHole(key.first, key.second) else null
            val next = key.third?.takeIf { aerialImagery }?.let { imageryRepository.forHole(key.first, it) }
            if (imageryFor == key) uiStateFlow.value = uiStateFlow.value.copy(imagery = current, nextImagery = next)
        }
    }

    /** Loads the image of the whole course the phone sent, once for each course. It arrives after the round starts. */
    private fun loadBackdrop(courseId: Long) {
        if (backdropFor == courseId) return
        backdropFor = courseId
        viewModelScope.launch {
            val loaded = if (aerialImagery) imageryRepository.forHole(courseId, OVERVIEW_IMAGERY_REF) else null
            if (backdropFor == courseId) uiStateFlow.value = uiStateFlow.value.copy(backdrop = loaded)
        }
    }

    /** Every hole of the round with its score, or what state it's in. */
    private fun scorecardOf(state: RoundState): List<ScorecardRow> {
        val scores = state.completedHoles.associateBy { it.holeRef }
        return state.holes.mapIndexed { index, hole ->
            val score = scores[hole.ref]
            ScorecardRow(
                holeRef = hole.ref,
                par = hole.par,
                shots = score?.let { it.shots.size + it.strokeAdjustment },
                putts = score?.putts,
                penalties = score?.penalties ?: 0,
                status = when {
                    score != null -> RowStatus.Played
                    index < state.holeIndex -> RowStatus.Skipped
                    index == state.holeIndex -> RowStatus.Current
                    else -> RowStatus.Upcoming
                },
            )
        }
    }

    /**
     * The walk to the tee of the hole being played, or null when the player isn't on the way to it. Once the player has
     * been at the tee, GPS that wanders a little farther doesn't bring the walk back.
     */
    private fun buildNextTee(state: RoundState, tracking: HoleTracking, accuracyMeters: Float?): NextTeeState? {
        val position = tracking.position ?: return null
        val hole = state.currentHole
        if (!HoleTracker.isWalkingToTee(LiveRound(state, tracking, tuning))) {
            // Not walking to a tee: the next walk starts from what its own track says, not from the last one's direction.
            facingTracker.reset()
            return null
        }
        // The way along the course's paths, when the setting is on and a path leads there.
        val path = if (walkOnPaths) walkPathFinder.route(state.course, position, WalkLayout.teePoint(hole, position)) else null
        return NextTeeState(
            holeRef = hole.ref,
            par = hole.par,
            scene = WalkLayout.build(hole, position, accuracyMeters?.toDouble(), headingDegrees = trueHeading(position), path = path),
        )
    }

    /** The same list for every confirmation, so it isn't built again with each GPS fix. */
    private var clubOptionsFor: ClubBag? = null
    private var clubOptionsCache: List<ClubOption> = emptyList()
    private val clubOptions: List<ClubOption>
        get() {
            if (clubOptionsFor !== bag) {
                clubOptionsFor = bag
                clubOptionsCache = bag.clubs.map(::clubOption)
            }
            return clubOptionsCache
        }

    /**
     * The club to recommend for the distance from the player to the pin, such as "7i", or "PW · Half" for a swing, with a long swing
     * name cut short. Null when the setting is off, or the player isn't in a position to hit: still walking to the tee, close to
     * the green, on it, or putting.
     */
    private fun recommendation(state: RoundState, tracking: HoleTracking): ClubRecommendation? {
        val position = tracking.position ?: return null
        if (!recommendClub || state.complete || tracking.onGreen || tracking.ballAt != null) return null
        if (HoleTracker.isWalkingToTee(LiveRound(state, tracking, tuning))) return null
        val hole = state.currentHole
        if (hole.distanceToGreenMeters(position) <= CLOSE_TO_GREEN_METERS) return null
        return ClubSuggester.recommend(bag, stats, hole, position, firstShotOfHole = state.shots.isEmpty(), playsLike = playsLike)
    }

    private fun clubOption(club: com.maphack.doublebogey.shared.club.Club) =
        ClubOption(club.id, club.name, club.shortName, club.swings.map { SwingOption(it.id, it.name, it.carryYards) }, club.typicalCarryYards)

    private fun buildConfirmState(state: RoundState, tracking: HoleTracking): ConfirmState? {
        val swing = manualSwing ?: tracking.pendingSwings.firstOrNull() ?: return null
        val hole = state.currentHole
        val distance = Geo.distanceYards(swing.position, hole.green?.let(Geo::centroid) ?: hole.line.last())
        val suggestion = ClubSuggester.suggestShot(
            bag, stats, PlaysLike.yards(distance.roundToInt(), if (playsLike) hole.heightChangeToAim(swing.position) else null),
            firstShotOfHole = state.nextStrokeNumber == 1,
            nearBunker = hole.isNearBunker(swing.position, ClubSuggester.NEAR_BUNKER_METERS),
        )
        return ConfirmState(
            step = confirmStep,
            clubs = clubOptions,
            suggestedClubId = suggestion?.club?.id,
            suggestedSwingId = suggestion?.swing?.id,
            selectedClub = bag.find(selectedClubId ?: "")?.let(::clubOption),
            selectedSwing = bag.find(selectedClubId ?: "")?.swing(selectedSwingId)?.let { SwingOption(it.id, it.name, it.carryYards) },
            rateHits = rateHits,
            unit = unit,
            pendingCount = tracking.pendingSwings.size + if (manualSwing != null) 1 else 0,
        )
    }

    private companion object {
        /** On or this close to the green, the distances to the hole's features are left off. 10 yards. */
        const val CLOSE_TO_GREEN_METERS = 9.144

        /** A swing's name is cut to this many characters in the recommendation, which curves along the edge of a small screen. */
        const val MAX_SWING_NAME_CHARS = 10

        /** On or this close to the green, the player can say where the ball is. 30 yards. */
        const val BALL_BUTTON_METERS = 27.432


        /** The map makes room for a shot this far behind the player, and no farther, so it keeps zooming in as they walk to the green. */
        const val SHOT_ROOM_METERS = 25.0
        const val HEADING_NOISE_DEGREES = 3.0

        /** Below this, the player is still standing at the spot they hit from. */
        const val MIN_SHOT_YARDS_TO_SHOW = 10
    }
}
