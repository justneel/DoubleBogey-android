package com.justneel.golfrangefinder.phone.round

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.phone.data.location.LocationSimulator
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.data.location.PlayerLocationSource
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.phone.sync.WatchConnection
import com.justneel.golfrangefinder.phone.sync.WatchDebugLink
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.WalkLayout
import com.justneel.golfrangefinder.shared.round.ClubStats
import com.justneel.golfrangefinder.shared.round.ClubSuggester
import com.justneel.golfrangefinder.shared.round.HoleTracker
import com.justneel.golfrangefinder.shared.round.HoleTracking
import com.justneel.golfrangefinder.shared.round.LiveRound
import com.justneel.golfrangefinder.shared.round.PendingSwing
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating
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
import javax.inject.Inject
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
    private val watchConnection: WatchConnection,
    private val simulator: LocationSimulator,
    private val watchDebugLink: WatchDebugLink,
    private val appSettings: AppSettingsRepository,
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
    private var confirmDismissed = false
    /** A shot the player is adding by hand. It lives here until they pick its club, so the round doesn't change before then. */
    private var manualSwing: PendingSwing? = null
    private var putts: Int? = null
    private var strokeAdjustment = 0
    private var editShots = 0
    private var editPutts = 2
    /** The shots and putts panel stays closed on the green until the player asks to save the hole. */
    private var greenPanelHidden = true
    private var openPanelOnGreen = false
    private var lastOnGreen: Boolean? = null
    private var arrivedAtTeeOf: Int? = null
    private var accuracyMeters: Float? = null
    private var watchConnected = false
    private var watchEnabled = true
    private var rateHits = true
    private var simulating = false
    private var target: LatLng? = null
    private var targetHoleRef: Int? = null

    private var imageryFor: Pair<Long, Int>? = null
    private var imagery: com.justneel.golfrangefinder.holemap.HoleImagery? = null
    private var backdrop: com.justneel.golfrangefinder.holemap.HoleImagery? = null
    private var backdropFor: Long? = null
    private var locationJob: Job? = null
    private var returnJob: Job? = null
    /** The shot tapped on the map, as its stroke number and its place in the queue of swings waiting for a club. */
    private var selectedShot: Pair<Int, Int>? = null

    init {
        viewModelScope.launch {
            bag = clubBagRepository.bag.first()
            stats = ClubStats.compute(roundRepository.all().flatMap { it.allShots })
            session.resume()
            publish()
            session.state.onEach { publish() }.launchIn(this)
            watchConnection.connected().onEach { watchConnected = it; publish() }.launchIn(this)
            appSettings.settings.onEach {
                watchEnabled = it.watchEnabled
                rateHits = it.rateHits
                simulating = BuildConfig.DEBUG && it.simulateLocation
                publish()
            }.launchIn(this)
        }
        startLocationUpdates()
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
        moveSimulatedPlayer(Geo.destination(from, bearing, meters))
    }

    private fun moveSimulatedPlayer(position: LatLng) {
        simulator.moveTo(position)
        viewModelScope.launch { watchDebugLink.sendPosition(position) }
        publish()
    }

    /** The compass bearing that is straight up on the map: toward the tee while walking to it, otherwise toward the target on the hole, or the hole's own direction near the green. */
    private fun upBearing(round: RoundState, tracking: HoleTracking, from: LatLng): Double =
        if (isWalkingToTee(round, tracking)) {
            Geo.bearingDegrees(from, WalkLayout.teePoint(round.currentHole, from))
        } else {
            HoleLayout.upBearing(round.currentHole, from, holdDirectionNearGreen = true)
        }

    /**
     * True while the player is on the way to the tee of the hole being played. Once the player has been at the tee,
     * GPS that wanders a little farther doesn't bring the way back.
     */
    private fun isWalkingToTee(round: RoundState, tracking: HoleTracking): Boolean =
        arrivedAtTeeOf != round.currentHole.ref && HoleTracker.isWalkingToTee(LiveRound(round, tracking))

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

    /** True when a tap at [spot] could be a request to measure: on or near the hole's ground, and not well behind the player. */
    private fun isWorthMeasuring(spot: LatLng): Boolean {
        val state = uiStateFlow.value
        val hole = state.hole ?: return false
        if (hole.distanceFromPlayMeters(spot) > MEASURE_MAX_OFF_COURSE_METERS) return false
        // "Behind" is away from the green, measured along the line from the player to it.
        val player = state.position.takeIf { state.isCurrentHole } ?: hole.tee
        val green = hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last()
        val toGreen = Geo.toLocal(player, green)
        val toSpot = Geo.toLocal(player, spot)
        val length = kotlin.math.hypot(toGreen.x, toGreen.y)
        if (length < 1.0) return true
        val along = (toSpot.x * toGreen.x + toSpot.y * toGreen.y) / length
        return along >= -MEASURE_MAX_BEHIND_METERS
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
    }

    // --- Shots ---

    /** For a swing the watch missed. The round only changes once the player picks a club. */
    fun onAddShot() {
        val position = session.state.value.tracking.position ?: return
        manualSwing = PendingSwing(position, System.currentTimeMillis())
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        confirmDismissed = false
        publish()
    }

    /** Adds the shot the player picked a club for: the one added by hand, or else the oldest swing waiting. */
    private fun confirm(clubId: String, rating: ShotRating) {
        val manual = manualSwing
        manualSwing = null
        if (manual != null) session.addShot(clubId, rating, manual.position, manual.timestampMs) else session.confirmShot(clubId, rating)
        resetConfirmation()
    }

    /** Moves on to rating the hit, or, when rating is off in Settings, confirms the shot as a good hit. */
    fun onClubSelected(clubId: String) {
        if (!rateHits) {
            confirm(clubId, ShotRating.Good)
            return
        }
        selectedClubId = clubId
        confirmStep = ConfirmStep.Rating
        publish()
    }

    /** Confirms the swing as a shot with the club the player picked, or with the suggested club if they picked none. */
    fun onShotRated(rating: ShotRating) {
        val clubId = selectedClubId ?: uiStateFlow.value.confirm?.suggestedClubId ?: return
        confirm(clubId, rating)
    }

    /** Backs out of rating to choose a different club. */
    fun onBackToClubs() {
        confirmStep = ConfirmStep.Club
        publish()
    }

    fun onNotAShot() {
        if (manualSwing != null) manualSwing = null else session.discardPending()
        resetConfirmation()
    }

    /** Closes the sheet and leaves a detected swing waiting. A shot being added by hand is dropped, since nothing was saved. */
    fun onConfirmDismissed() {
        if (manualSwing != null) {
            manualSwing = null
            resetConfirmation()
            return
        }
        confirmDismissed = true
        publish()
    }

    fun onConfirmReopened() {
        confirmDismissed = false
        publish()
    }

    private fun resetConfirmation() {
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        confirmDismissed = false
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

    /** Changes the shots to the green on the stepper, for a shot the watch missed or recorded by mistake. It can't go below zero. */
    fun onShotsChanged(delta: Int) {
        if (uiStateFlow.value.editingPastHole) {
            editShots = (editShots + delta).coerceIn(0, MAX_EDITED_SHOTS)
            scheduleReturnToCurrentHole()
        } else {
            val recorded = uiStateFlow.value.shotsOnHole
            strokeAdjustment = (strokeAdjustment + delta).coerceIn(-recorded, MAX_SHOT_ADJUSTMENT)
        }
        publish()
    }

    /** Scores the hole being played, or, looking at an earlier hole, saves its fixed score and goes back to the hole being played. */
    fun onSaveHole() {
        val state = uiStateFlow.value
        if (state.editingPastHole) {
            session.editHoleScore(state.holeRef, editShots, editPutts)
            viewedHoleRef = null
            publish()
        } else {
            session.finishHole(state.putts, strokeAdjustment)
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
        // A new round starts with the virtual player on the tee. Moving publishes again, so the round is marked as placed first.
        if (simulating && simulator.placedForRound != round.roundId) {
            simulator.placedForRound = round.roundId
            moveSimulatedPlayer(round.currentHole.tee)
        }
        // A new hole starts with a clean slate: the map follows the player, and nothing is half-confirmed.
        if (lastPlayedHoleRef != playing.ref) {
            lastPlayedHoleRef = playing.ref
            arrivedAtTeeOf = null
            viewedHoleRef = null
            putts = null
            strokeAdjustment = 0
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            confirmDismissed = false
            manualSwing = null
        }
        // Standing at the tee ends the walk to it for this hole.
        val tracking = sessionState.tracking
        val position = tracking.position
        if (position != null && !round.complete && !tracking.onGreen &&
            Geo.distanceMeters(position, WalkLayout.teePoint(playing, position)) <= HoleTracker.ARRIVE_AT_TEE_METERS
        ) {
            arrivedAtTeeOf = playing.ref
        }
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
            par = viewed.effectivePar,
            lengthYards = viewed.lengthYards.roundToInt(),
            isCurrentHole = viewed.ref == playing.ref,
            editingPastHole = editing,
            currentHoleRef = playing.ref,
            canGoToPreviousHole = viewedIndex > 0,
            canGoToNextHole = viewedIndex < round.holes.lastIndex,
            onGreen = tracking.onGreen,
            walkingToTee = walking && viewed.ref == playing.ref,
            shotsOnHole = if (editing) 0 else round.shots.size,
            lastShotYards = lastShotYards(round, tracking),
            selectedShot = shotsOnMap(round, tracking, viewed.ref).firstOrNull { it.canDelete && (it.strokeNumber to it.pendingIndex) == selectedShot },
            closeToGreen = position != null && playing.distanceToGreenMeters(position) <= CLOSE_TO_GREEN_METERS,
            canMarkBall = canMarkBall(round, tracking),
            position = tracking.position,
            accuracyMeters = accuracyMeters,
            imagery = imagery.takeIf { imageryFor == round.course.osmId to viewed.ref },
            backdrop = backdrop.takeIf { backdropFor == round.course.osmId },
            watchConnected = watchConnected,
            watchEnabled = watchEnabled,
            putts = if (editing) editPutts else putts ?: round.puttSuggestion,
            strokeAdjustment = if (editing) editShots else strokeAdjustment,
            greenPanelHidden = greenPanelHidden,
            confirm = buildConfirmState(round, tracking),
            nextHoleRef = round.holes.getOrNull(viewedIndex + 1)?.ref,
            shots = shotsOnMap(round, tracking, viewed.ref),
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
    private fun shotsOnMap(round: RoundState, tracking: HoleTracking, holeRef: Int): List<ShotOnMap> {
        val shots = if (holeRef == round.currentHole.ref) round.shots else round.completedHoles.firstOrNull { it.holeRef == holeRef }?.shots.orEmpty()
        val current = holeRef == round.currentHole.ref
        val taken = shots.map {
            ShotOnMap(it.from, bag.find(it.clubId)?.shortName ?: it.clubId, strokeNumber = if (current) it.strokeNumber else 0, yards = it.distanceYards)
        }
        // A swing still waiting for a club is on the map too, so it can be taken away without picking a club.
        val waiting = if (current) tracking.pendingSwings.mapIndexed { i, swing -> ShotOnMap(swing.position, "?", pendingIndex = i) } else emptyList()
        return taken + waiting
    }

    /** The player is at the green, the last shot has no end yet, and no swing is waiting after it. */
    private fun canMarkBall(round: RoundState, tracking: HoleTracking): Boolean {
        val position = tracking.position ?: return false
        return !round.complete && round.shots.isNotEmpty() && tracking.pendingSwings.isEmpty() && tracking.ballAt == null &&
            round.currentHole.distanceToGreenMeters(position) <= BALL_BUTTON_METERS
    }

    // --- Shots on the map ---

    /** Selects a shot the player tapped, or, tapping the selected one again, lets go of it. */
    fun onShotTapped(shot: ShotOnMap) {
        if (!shot.canDelete) return
        val key = shot.strokeNumber to shot.pendingIndex
        selectedShot = key.takeIf { it != selectedShot }
        publish()
    }

    fun onShotSelectionCleared() {
        selectedShot = null
        publish()
    }

    /** Takes the selected shot away, for a swing that wasn't one. */
    fun onDeleteSelectedShot() {
        val (stroke, pending) = selectedShot ?: return
        selectedShot = null
        if (pending >= 0) session.deletePendingSwing(pending) else session.deleteShot(stroke)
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

    private fun buildConfirmState(round: RoundState, tracking: HoleTracking): ConfirmState? {
        val swing = manualSwing ?: tracking.pendingSwings.firstOrNull() ?: return null
        val hole = round.currentHole
        val yardsToPin = Geo.distanceYards(swing.position, hole.green?.let(Geo::centroid) ?: hole.line.last()).roundToInt()
        fun option(id: String) = bag.find(id)?.let { ClubOption(it.id, it.name, it.shortName) }
        return ConfirmState(
            step = confirmStep,
            clubs = bag.clubs.map { ClubOption(it.id, it.name, it.shortName) },
            suggestedClubId = ClubSuggester.suggest(bag, stats, yardsToPin)?.id,
            selectedClub = selectedClubId?.let(::option),
            strokeNumber = round.nextStrokeNumber,
            yardsToPin = yardsToPin,
            pendingCount = tracking.pendingSwings.size + if (manualSwing != null) 1 else 0,
            dismissed = confirmDismissed,
        )
    }

    private companion object {
        const val MAX_PUTTS = 9

        /** On or this close to the green, the distances to the hole's features are left off. 10 yards. */
        const val CLOSE_TO_GREEN_METERS = 9.144

        /** On or this close to the green, the player can say where the ball is. 30 yards. */
        const val BALL_BUTTON_METERS = 27.432

        /** How long a hole other than the one in play stays on the map without a touch. */
        const val RETURN_TO_CURRENT_HOLE_MS = 60_000L

        /**
         * A tap farther than this from the hole's own ground, meaning its line of play, fairways, green, hazards, and
         * tees, isn't a place to measure to.
         */
        const val MEASURE_MAX_OFF_COURSE_METERS = 25.0

        /** A tap farther than this behind the player, away from the green, isn't a place to measure to. */
        const val MEASURE_MAX_BEHIND_METERS = 30.0

        /** The most shots the stepper takes for an earlier hole. */
        const val MAX_EDITED_SHOTS = 30

        /** How many strokes the shots stepper can add to the ones recorded. */
        const val MAX_SHOT_ADJUSTMENT = 20

    }
}
