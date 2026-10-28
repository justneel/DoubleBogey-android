package com.maphack.doublebogey.phone.round

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.course.HoleImageryLoader
import com.maphack.doublebogey.phone.BuildConfig
import com.maphack.doublebogey.phone.data.location.CompassHeading
import com.maphack.doublebogey.phone.data.location.HeadingSource
import com.maphack.doublebogey.phone.data.location.LocationSimulator
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.data.location.PlayerLocationSource
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.sync.WatchConnection
import com.maphack.doublebogey.phone.sync.WindFeed
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.phone.sync.WatchDebugLink
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.scene.HoleLayout
import com.maphack.doublebogey.shared.route.WalkPathFinder
import com.maphack.doublebogey.shared.scene.WalkLayout
import com.maphack.doublebogey.shared.round.ClubStats
import com.maphack.doublebogey.shared.round.ClubSuggester
import com.maphack.doublebogey.shared.round.PlaysLike
import com.maphack.doublebogey.shared.round.HoleTracker
import com.maphack.doublebogey.shared.settings.TrackingTuning
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.LiveRound
import com.maphack.doublebogey.shared.round.PendingSwing
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.RoundState
import com.maphack.doublebogey.shared.round.Shot
import com.maphack.doublebogey.shared.round.ShotRating
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import android.hardware.GeomagneticField
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns the round in [RoundSession] into what the round screen shows. It also holds the parts that only matter to
 * the screen: which hole is on the map, which step of confirming a shot is showing, and the putts stepper.
 */
@HiltViewModel
class RoundViewModel @Inject constructor(
    private val session: RoundSession,
    private val clubBagRepository: ClubBagRepository,
    private val roundRepository: RoundRepository,
    private val imageryLoader: HoleImageryLoader,
    private val locationSource: PlayerLocationSource,
    private val headingSource: HeadingSource,
    private val watchConnection: WatchConnection,
    private val simulator: LocationSimulator,
    private val watchDebugLink: WatchDebugLink,
    private val appSettings: AppSettingsRepository,
    private val windFeed: WindFeed,
) : ViewModel() {

    private val uiStateFlow = MutableStateFlow(RoundViewState())
    val uiState: StateFlow<RoundViewState> = uiStateFlow.asStateFlow()

    private var bag: ClubBag = ClubBag.Default
    private var stats: Map<String, ClubStats> = emptyMap()

    /** The hole the player is looking at, or null to follow the hole being played. */
    private var viewedHoleRef: Int? = null
    private var lastPlayedHoleRef: Int? = null
    private var confirmStep = ConfirmStep.Club
    private var selectedClubId: String? = null
    private var selectedSwingId: String? = null
    private var swingPicked = false
    /**
     * The shot the player is adding by hand. It lives here until they pick its club, so the round doesn't change before
     * then. The phone has no swing detector: swings the watch detects are confirmed on the watch.
     */
    private var manualSwing: PendingSwing? = null
    private var putts: Int? = null
    private var strokeAdjustment = 0
    /** The penalty strokes the player set on the panel that saves the hole. Null until they do: the ones added so far count. */
    private var penalties: Int? = null
    private var editPenalties = 0
    private var editShots = 0
    private var editPutts = 2
    /** The shots and putts panel stays closed on the green until the player asks to save the hole. */
    private var greenPanelHidden = true
    private var openPanelOnGreen = false
    private var lastOnGreen: Boolean? = null
    private var accuracyMeters: Float? = null
    /** The compass heading, and whether it points to magnetic north. Null until the compass reports one. */
    private var compass: CompassHeading? = null
    private var trueHeading: Double? = null
    private var watchConnected = false
    private var watchEnabled = true
    private var rateHits = true
    private var recommendClub = true
    private var playsLike = true
    private var showWind = true
    private var wind: Wind? = null
    private var tuning = TrackingTuning()
    private var pastShots: List<com.maphack.doublebogey.shared.round.Shot> = emptyList()
    private var simulating = false
    private var aerialImagery = true
    private var unit = DistanceUnit.Yards
    private var showShotMarkers = true
    private var showWalkToTee = true
    private var walkOnPaths = true
    private val walkPathFinder = WalkPathFinder()
    private var target: LatLng? = null
    private var targetHoleRef: Int? = null

    private var imageryFor: Pair<Long, Int>? = null
    private var imagery: com.maphack.doublebogey.holemap.HoleImagery? = null
    private var backdrop: com.maphack.doublebogey.holemap.HoleImagery? = null
    private var backdropFor: Long? = null
    private var locationJob: Job? = null
    private var returnJob: Job? = null
    /** The stroke number of the shot tapped on the map. */
    private var selectedShot: Int? = null

    init {
        viewModelScope.launch {
            bag = clubBagRepository.bag.first()
            pastShots = roundRepository.all().flatMap { it.allShots }
            stats = ClubStats.compute(pastShots, playsLike)
            session.resume()
            publish()
            session.state.onEach { publish() }.launchIn(this)
            watchConnection.connected().onEach { watchConnected = it; publish() }.launchIn(this)
            windFeed.wind.onEach { wind = it; publish() }.launchIn(this)
            appSettings.settings.onEach {
                watchEnabled = it.watchEnabled
                rateHits = it.rateHits
                recommendClub = it.recommendClub
                showWind = it.showWind
                tuning = it.forWatch.tuning
                if (playsLike != it.playsLike) {
                    playsLike = it.playsLike
                    stats = ClubStats.compute(pastShots, playsLike)
                }
                unit = DistanceUnit.of(it.useMeters)
                showShotMarkers = it.showShotMarkers
                showWalkToTee = it.showWalkToTee
                walkOnPaths = it.walkOnPaths
                simulating = BuildConfig.DEBUG && it.simulateLocation
                // Aerial images on or off: the maps ask for their images again, and draw the shapes alone when they are off.
                if (aerialImagery != it.aerialImagery) {
                    aerialImagery = it.aerialImagery
                    imageryFor = null
                    backdropFor = null
                }
                publish()
            }.launchIn(this)
            // The tiles arrive while the round is played. A map that has no image asks again when more arrive.
            imageryLoader.updates.onEach {
                if (imagery == null) imageryFor = null
                if (backdrop == null) backdropFor = null
                publish()
            }.launchIn(this)
        }
        startLocationUpdates()
        headingSource.headings().onEach(::onHeading).catch { }.launchIn(viewModelScope)
    }

    /** Starts reading the phone's GPS. Call it again after the player grants location permission. */
    fun startLocationUpdates() {
        locationJob?.cancel()
        locationJob = locationSource.locations()
            .onEach { fix ->
                val changed = accuracyMeters?.roundToInt() != fix.accuracyMeters.roundToInt()
                accuracyMeters = fix.accuracyMeters
                session.onPosition(fix.position)
                if (changed) publish()
            }
            .catch { }
            .launchIn(viewModelScope)
    }

    // --- Compass ---

    /** Only the walk to the next tee uses the heading, so other screens aren't redrawn for it. A turn of a few degrees is ignored as sensor noise. */
    private fun onHeading(heading: CompassHeading) {
        compass = heading
        val position = session.state.value.tracking.position
        val trueDegrees = if (heading.magnetic && position != null) {
            val declination = GeomagneticField(position.lat.toFloat(), position.lon.toFloat(), 0f, System.currentTimeMillis()).declination
            (heading.degrees + declination + 360.0) % 360.0
        } else {
            heading.degrees.toDouble()
        }
        val previous = trueHeading
        if (previous != null && abs(Geo.angleDeltaDegrees(previous, trueDegrees)) < HEADING_NOISE_DEGREES) return
        trueHeading = trueDegrees
        if (uiStateFlow.value.walkingToTee) publish()
    }

    // --- Debug simulation ---

    /** Moves the virtual player [meters] in [direction] on the screen. Call it repeatedly while the arrow is held. */
    fun onSimulateStep(direction: SimulationDirection, meters: Double = SimulationSpeed.START_METERS) {
        val sessionState = session.state.value
        val round = sessionState.round ?: return
        val from = simulator.position.value ?: sessionState.tracking.position ?: return
        val up = upBearing(round, sessionState.tracking, from)
        val bearing = when (direction) {
            SimulationDirection.Up -> up
            SimulationDirection.Right -> up + 90.0
            SimulationDirection.Down -> up + 180.0
            SimulationDirection.Left -> up - 90.0
        }
        simulator.face(bearing)
        moveSimulatedPlayer(Geo.destination(from, bearing, meters))
    }

    private fun moveSimulatedPlayer(position: LatLng) {
        simulator.moveTo(position)
        viewModelScope.launch { watchDebugLink.sendPosition(position) }
        publish()
    }

    /** The compass bearing that is straight up on the map: toward the tee while walking to it, otherwise toward the target on the hole, or the hole's own direction near the green. */
    private fun upBearing(round: RoundState, tracking: HoleTracking, from: LatLng): Double =
        if (showWalkToTee && isWalkingToTee(round, tracking)) {
            Geo.bearingDegrees(from, WalkLayout.teePoint(round.currentHole, from))
        } else {
            HoleLayout.upBearing(round.currentHole, from, holdDirectionNearGreen = true)
        }

    /**
     * True while the player is on the way to the tee of the hole being played. Once the player has been at the tee,
     * GPS that wanders a little farther doesn't bring the way back.
     */
    private fun isWalkingToTee(round: RoundState, tracking: HoleTracking): Boolean =
        HoleTracker.isWalkingToTee(LiveRound(round, tracking, tuning))

    // --- Measuring on the map ---

    /**
     * Puts the measuring target at [position], on the hole on the map, or takes it away when [position] is null. A tap
     * far from the hole's ground, such as in the trees well past the edge of the fairway, or well behind the player, away from the green,
     * isn't a request to measure there, so it's ignored and the target stays where it was.
     */
    fun onTargetChanged(position: LatLng?) {
        if (position != null && !isWorthMeasuring(position)) return
        target = position
        targetHoleRef = uiStateFlow.value.holeRef
        publish()
    }

    /** False for a spot [onTargetChanged] would ignore, so the screen can take the measurement away instead. */
    fun isWorthMeasuring(spot: LatLng): Boolean {
        val state = uiStateFlow.value
        val hole = state.hole ?: return false
        val player = state.position.takeIf { state.isCurrentHole } ?: hole.tee
        return hole.isWorthMeasuringTo(player, spot)
    }

    // --- Moving around the course ---

    /** Looks at the hole before the one on the map, where its score can be fixed. */
    fun onPreviousHole() = moveViewedHole(-1)

    /**
     * On the hole being played, moves the round on to the next hole, as if the player were there, which is for a player who
     * didn't score the hole they left. Looking at an earlier hole, it goes on to the one after it.
     */
    fun onNextHole() {
        val round = session.state.value.round ?: return
        if (viewedHoleRef == null) {
            val next = round.nextHole ?: return
            session.goToHole(next.ref)
        } else {
            moveViewedHole(1)
        }
    }

    /** Goes back to the hole being played. */
    fun onBackToCurrentHole() {
        viewedHoleRef = null
        returnJob?.cancel()
        publish()
    }

    /** Goes back to the hole being played after a minute without a touch, so a player who looks at another hole doesn't have to remember to return. */
    private fun scheduleReturnToCurrentHole() {
        returnJob?.cancel()
        if (viewedHoleRef == null) return
        returnJob = viewModelScope.launch {
            delay(RETURN_TO_CURRENT_HOLE_MS)
            onBackToCurrentHole()
        }
    }

    private fun moveViewedHole(delta: Int) {
        val round = session.state.value.round ?: return
        val current = round.holes.indexOfFirst { it.ref == (viewedHoleRef ?: round.currentHole.ref) }
        val target = round.holes.getOrNull(current + delta) ?: return
        viewedHoleRef = target.ref.takeIf { it != round.currentHole.ref }
        startEditing(round)
        scheduleReturnToCurrentHole()
        publish()
    }

    /** Starts the score of the earlier hole on the map from the one it has, or from nothing if it was skipped. */
    private fun startEditing(round: RoundState) {
        val ref = viewedHoleRef ?: return
        val saved = round.completedHoles.firstOrNull { it.holeRef == ref }
        editShots = saved?.let { it.shots.size + it.strokeAdjustment } ?: 0
        editPutts = saved?.putts ?: round.puttSuggestion
        editPenalties = saved?.penalties ?: 0
    }

    // --- Shots ---

    /** For a swing the watch missed. The round only changes once the player picks a club. */
    fun onAddShot() {
        val position = session.state.value.tracking.position ?: return
        manualSwing = PendingSwing(position, System.currentTimeMillis())
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        publish()
    }

    /** Adds the shot the player picked a club for. */
    private fun confirm(clubId: String, rating: ShotRating, swingId: String?) {
        val manual = manualSwing ?: return
        manualSwing = null
        session.addShot(clubId, rating, manual.position, manual.timestampMs, swingId)
        resetConfirmation()
    }

    /** Picks the club. With rating on, a thumb then confirms the shot. With rating off, **Save** does. */
    fun onClubSelected(clubId: String) {
        selectedClubId = clubId
        // Another club has swings of its own, so the swing starts over.
        selectedSwingId = null
        swingPicked = false
        confirmStep = ConfirmStep.Rating
        publish()
    }

    /** Picks how the club was swung, for a club with swings. A null swing is a full swing. */
    fun onSwingSelected(swingId: String?) {
        selectedSwingId = swingId
        swingPicked = true
        publish()
    }

    /** Confirms the swing as a shot with the club the player picked, or with the suggested club if they picked none. */
    /** Saves the shot as a good hit with the selected club, or the suggested one. This is what rating off uses in place of a thumb. */
    fun onSaveShot() = onShotRated(ShotRating.Good)

    fun onShotRated(rating: ShotRating) {
        val confirmState = uiStateFlow.value.confirm
        val clubId = selectedClubId ?: confirmState?.suggestedClubId ?: return
        // The swing the player picked. Before they pick one, the suggested swing counts, if the suggested club is the one being used.
        val swingId = when {
            swingPicked -> selectedSwingId
            clubId == confirmState?.suggestedClubId -> confirmState.suggestedSwingId
            else -> null
        }
        confirm(clubId, rating, swingId)
    }

    /** Backs out of rating to choose a different club. */
    fun onBackToClubs() {
        confirmStep = ConfirmStep.Club
        publish()
    }

    /** Closes the sheet. A shot being added by hand is dropped, since nothing was saved. */
    fun onConfirmDismissed() {
        manualSwing = null
        resetConfirmation()
    }

    private fun resetConfirmation() {
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        selectedSwingId = null
        swingPicked = false
        publish()
    }

    // --- Green and next hole ---

    /** Save score, before the player is on the green: marks the green and goes straight to the panel that saves the hole. */
    fun onMarkOnGreen() {
        openPanelOnGreen = true
        session.markOnGreen()
    }

    fun onPuttsChanged(delta: Int) {
        if (uiStateFlow.value.editingPastHole) {
            editPutts = (editPutts + delta).coerceIn(0, MAX_PUTTS)
            scheduleReturnToCurrentHole()
        } else {
            putts = ((putts ?: uiStateFlow.value.putts) + delta).coerceIn(0, MAX_PUTTS)
        }
        publish()
    }

    fun onPenaltiesChanged(delta: Int) {
        if (uiStateFlow.value.editingPastHole) {
            editPenalties = (editPenalties + delta).coerceIn(0, RoundEngine.MAX_PENALTY_STROKES)
            scheduleReturnToCurrentHole()
        } else {
            penalties = ((penalties ?: uiStateFlow.value.penalties) + delta).coerceIn(0, RoundEngine.MAX_PENALTY_STROKES)
        }
        publish()
    }

    /** Hides the panel that saves the hole, so the player can look at the map. */
    fun onGreenPanelHidden() {
        greenPanelHidden = true
        publish()
    }

    /** Brings the panel that saves the hole back. */
    fun onGreenPanelShown() {
        greenPanelHidden = false
        publish()
    }

    /** The untracked shots the watch added on the hole in play. They are shots to the green without a club or position. */
    private fun untrackedShots() = session.state.value.round?.untrackedShots ?: 0

    /** Changes the shots to the green on the stepper, for a shot the watch missed or recorded by mistake. It can't go below zero. */
    fun onShotsChanged(delta: Int) {
        if (uiStateFlow.value.editingPastHole) {
            editShots = (editShots + delta).coerceIn(0, MAX_EDITED_SHOTS)
            scheduleReturnToCurrentHole()
        } else {
            // Untracked shots, added on the watch, already count as shots to the green, so the player can take off those too.
            val recorded = uiStateFlow.value.shotsOnHole + untrackedShots()
            strokeAdjustment = (strokeAdjustment + delta).coerceIn(-recorded, MAX_SHOT_ADJUSTMENT)
        }
        publish()
    }

    /** Scores the hole being played, or, looking at an earlier hole, saves its fixed score and goes back to the hole being played. */
    fun onSaveHole() {
        val state = uiStateFlow.value
        if (state.editingPastHole) {
            session.editHoleScore(state.holeRef, editShots, editPutts, editPenalties)
            viewedHoleRef = null
            publish()
        } else {
            session.finishHole(state.putts, strokeAdjustment + untrackedShots(), state.penalties)
        }
    }


    fun onEndRound() = session.endRound()

    /** Called once the screen has moved on from a finished round. */
    fun onFinishedHandled() = session.acknowledgeFinished()

    // --- State plumbing ---

    private fun publish() {
        val sessionState = session.state.value
        val round = sessionState.round
        if (round == null) {
            uiStateFlow.value = uiStateFlow.value.copy(loading = false, hasRound = false, finishedRoundId = sessionState.finishedRoundId)
            return
        }
        val playing = round.currentHole
        // A new round starts with the virtual player on the tee, or, when the hole in play already has shots, where the last one
        // was hit, so a round picked up part way through carries on from there. Moving publishes again, so the round is marked as placed first.
        if (simulating && simulator.placedForRound != round.roundId) {
            simulator.placedForRound = round.roundId
            moveSimulatedPlayer(round.shots.lastOrNull()?.from ?: round.currentHole.tee)
        }
        // A new hole starts with a clean slate: the map follows the player, and nothing is half-confirmed.
        if (lastPlayedHoleRef != playing.ref) {
            lastPlayedHoleRef = playing.ref
            viewedHoleRef = null
            putts = null
            strokeAdjustment = 0
            penalties = null
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            manualSwing = null
        }
        // Standing at the tee ends the walk to it for this hole (HoleTracking.atTee).
        val tracking = sessionState.tracking
        val position = tracking.position
        val walking = isWalkingToTee(round, tracking)
        // Reaching the green doesn't open the panel. It opens when the player taps Save score or Save hole.
        if (tracking.onGreen != lastOnGreen) {
            lastOnGreen = tracking.onGreen
            greenPanelHidden = !openPanelOnGreen
            openPanelOnGreen = false
        }
        val viewed = round.holes.firstOrNull { it.ref == viewedHoleRef } ?: playing
        val viewedIndex = round.holes.indexOfFirst { it.ref == viewed.ref }
        val editing = viewed.ref != playing.ref && viewedIndex < round.holeIndex
        loadImagery(round.course.osmId, viewed.ref)
        loadBackdrop(round.course.osmId)

        uiStateFlow.value = uiStateFlow.value.copy(
            loading = false,
            hasRound = true,
            hole = viewed,
            holeRef = viewed.ref,
            par = viewed.par,
            // The yardage the course prints, when the round has its scorecard, and otherwise the length of the mapped hole.
            lengthYards = round.course.cardYards(round.teeId, viewed.ref) ?: viewed.lengthYards.roundToInt(),
            isCurrentHole = viewed.ref == playing.ref,
            editingPastHole = editing,
            currentHoleRef = playing.ref,
            canGoToPreviousHole = viewedIndex > 0,
            canGoToNextHole = viewedIndex < round.holes.lastIndex,
            onGreen = tracking.onGreen,
            walkingToTee = walking && showWalkToTee && viewed.ref == playing.ref,
            walkRoute = if (walking && showWalkToTee && walkOnPaths && viewed.ref == playing.ref && position != null) {
                walkPathFinder.route(round.course, position, WalkLayout.teePoint(playing, position))
            } else {
                null
            },
            unit = unit,
            headingDegrees = trueHeading,
            shotsOnHole = if (editing) 0 else round.shots.size,
            lastShotYards = lastShotYards(round, tracking),
            wind = windState(viewed, position),
            recommendation = recommendation(round, tracking, isCurrent = viewed.ref == playing.ref, walking = walking),
            selectedShot = if (!showShotMarkers) null else shotsOnMap(round, viewed.ref).firstOrNull { it.canDelete && it.strokeNumber == selectedShot },
            closeToGreen = position != null && playing.distanceToGreenMeters(position) <= CLOSE_TO_GREEN_METERS,
            canMarkBall = canMarkBall(round, tracking),
            position = tracking.position,
            accuracyMeters = accuracyMeters,
            imagery = imagery.takeIf { imageryFor == round.course.osmId to viewed.ref },
            backdrop = backdrop.takeIf { backdropFor == round.course.osmId },
            watchConnected = watchConnected,
            watchEnabled = watchEnabled,
            putts = if (editing) editPutts else putts ?: round.puttSuggestion,
            strokeAdjustment = if (editing) editShots else strokeAdjustment + round.untrackedShots,
            penalties = if (editing) editPenalties else penalties ?: round.penaltyStrokes,
            penaltyStrokes = round.penaltyStrokes.takeIf { !editing } ?: 0,
            greenPanelHidden = greenPanelHidden,
            confirm = buildConfirmState(round),
            nextHoleRef = round.holes.getOrNull(viewedIndex + 1)?.ref,
            shots = if (showShotMarkers) shotsOnMap(round, viewed.ref) else emptyList(),
            rateHits = rateHits,
            ballAt = tracking.ballAt.takeIf { viewed.ref == round.currentHole.ref },
            measureTarget = target.takeIf { targetHoleRef == viewed.ref },
            simulating = simulating,
            finishedRoundId = sessionState.finishedRoundId,
        )
    }

    /** Loads the image of the whole course, once for each course. */
    private fun loadBackdrop(courseId: Long) {
        if (backdropFor == courseId) return
        backdropFor = courseId
        backdrop = null
        viewModelScope.launch {
            val loaded = imageryLoader.overview(courseId)
            if (backdropFor == courseId) {
                backdrop = loaded
                publish()
            }
        }
    }

    /** Loads the image of the hole on the map, whenever that hole changes. */
    private fun loadImagery(courseId: Long, holeRef: Int) {
        val key = courseId to holeRef
        if (imageryFor == key) return
        imageryFor = key
        imagery = null
        viewModelScope.launch {
            val loaded = imageryLoader.forHole(courseId, holeRef)
            if (imageryFor == key) {
                imagery = loaded
                publish()
            }
        }
    }

    /**
     * How far the last shot went. It's final once the next shot starts. Until then it's the distance from where the
     * player hit to where they stand now, which grows as they walk to the ball.
     */
    /** The shots taken on [holeRef], where each was hit. */
    private fun shotsOnMap(round: RoundState, holeRef: Int): List<ShotOnMap> {
        val shots = if (holeRef == round.currentHole.ref) round.shots else round.completedHoles.firstOrNull { it.holeRef == holeRef }?.shots.orEmpty()
        val current = holeRef == round.currentHole.ref
        return shots.map {
            ShotOnMap(it.from, bag.find(it.clubId)?.shortName ?: it.clubId, strokeNumber = if (current) it.strokeNumber else 0, yards = it.distanceYards, rating = it.rating)
        }
    }

    /** The player is at the green and the last shot has no end yet. */
    private fun canMarkBall(round: RoundState, tracking: HoleTracking): Boolean {
        val position = tracking.position ?: return false
        return !round.complete && round.shots.isNotEmpty() && tracking.ballAt == null &&
            round.currentHole.distanceToGreenMeters(position) <= BALL_BUTTON_METERS
    }

    // --- Shots on the map ---

    /** Selects a shot the player tapped, or, tapping the selected one again, lets go of it. */
    fun onShotTapped(shot: ShotOnMap) {
        if (!shot.canDelete) return
        selectedShot = shot.strokeNumber.takeIf { it != selectedShot }
        publish()
    }

    fun onShotSelectionCleared() {
        selectedShot = null
        publish()
    }

    /** Takes the selected shot away, for a swing that wasn't one. */
    fun onDeleteSelectedShot() {
        val stroke = selectedShot ?: return
        selectedShot = null
        session.deleteShot(stroke)
        publish()
    }

    /** Says the last shot ended here. */
    fun onBallHere() = session.markBallHere()

    private fun lastShotYards(round: RoundState, tracking: HoleTracking): Int? {
        val last = round.shots.lastOrNull() ?: return null
        // A shot that went almost nowhere, such as one added by hand where the player stood, has nothing to report.
        if (last.distanceYards != null) return last.measuredDistanceYards
        val position = tracking.position ?: return null
        return Geo.distanceYards(last.from, position).roundToInt().takeIf { it >= Shot.MIN_MEASURED_YARDS }
    }

    /**
     * The club to recommend for the distance from the player to the pin, such as "7i", or "PW · Half swing" for a swing, and with
     * Plays like on, the distance the shot plays and the climb or drop behind it. Null when the setting is off, or the player isn't
     * in a position to hit: not on the hole in play, still walking to its tee, close to the green, on it, or putting.
     */
    /** The wind along the line from the player (or the tee, with no position) to the pin, or null while the setting is off or no wind is known. */
    private fun windState(hole: Hole, position: LatLng?): WindState? {
        val current = wind?.takeIf { showWind } ?: return null
        val aim = hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.lastOrNull() ?: return null
        val from = position ?: hole.line.firstOrNull() ?: return null
        if (Geo.distanceMeters(from, aim) < 1.0) return null
        val onLine = current.relativeTo(Geo.bearingDegrees(from, aim))
        return WindState(current.speedText(unit), onLine.kind, onLine.towardDegrees.toFloat())
    }

    private fun recommendation(round: RoundState, tracking: HoleTracking, isCurrent: Boolean, walking: Boolean): ClubRecommendationState? {
        val position = tracking.position ?: return null
        if (!recommendClub || !isCurrent || walking || round.complete || tracking.onGreen || tracking.ballAt != null) return null
        val hole = round.currentHole
        if (hole.distanceToGreenMeters(position) <= CLOSE_TO_GREEN_METERS) return null
        val rec = ClubSuggester.recommend(bag, stats, hole, position, firstShotOfHole = round.shots.isEmpty(), playsLike = playsLike) ?: return null
        return ClubRecommendationState(rec.choice.label(), rec.flatYards, rec.playsLikeYards.takeIf { rec.adjustmentYards != null })
    }

    private fun buildConfirmState(round: RoundState): ConfirmState? {
        val swing = manualSwing ?: return null
        val hole = round.currentHole
        val yardsToPin = Geo.distanceYards(swing.position, hole.green?.let(Geo::centroid) ?: hole.line.last()).roundToInt()
        fun option(club: com.maphack.doublebogey.shared.club.Club) =
            ClubOption(club.id, club.name, club.shortName, club.swings.map { SwingOption(it.id, it.name, it.carryYards) }, club.typicalCarryYards)
        val suggestion = ClubSuggester.suggestShot(
            bag, stats, PlaysLike.yards(yardsToPin, if (playsLike) hole.heightChangeToAim(swing.position) else null),
            firstShotOfHole = round.nextStrokeNumber == 1,
            nearBunker = hole.isNearBunker(swing.position, ClubSuggester.NEAR_BUNKER_METERS),
        )
        return ConfirmState(
            step = confirmStep,
            clubs = bag.clubs.map(::option),
            suggestedClubId = suggestion?.club?.id,
            suggestedSwingId = suggestion?.swing?.id,
            selectedClub = selectedClubId?.let { bag.find(it) }?.let(::option),
            selectedSwingId = selectedSwingId,
            swingPicked = swingPicked,
            strokeNumber = round.nextStrokeNumber,
            yardsToPin = yardsToPin,
            unit = unit,
            rateHits = rateHits,
        )
    }

    private companion object {
        const val MAX_PUTTS = 9

        /** On or this close to the green, the distances to the hole's features are left off. 10 yards. */
        const val CLOSE_TO_GREEN_METERS = 9.144
        const val HEADING_NOISE_DEGREES = 3.0

        /** On or this close to the green, the player can say where the ball is. 30 yards. */
        const val BALL_BUTTON_METERS = 27.432

        /** How long a hole other than the one in play stays on the map without a touch. */
        const val RETURN_TO_CURRENT_HOLE_MS = 60_000L

        /** The most shots the stepper takes for an earlier hole. */
        const val MAX_EDITED_SHOTS = 30

        /** How many strokes the shots stepper can add to the ones recorded. */
        const val MAX_SHOT_ADJUSTMENT = 20

    }
}
