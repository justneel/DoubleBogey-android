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
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
    private var putts: Int? = null
    private var strokeAdjustment = 0
    private var greenPanelHidden = false
    private var lastPhase: HolePhase? = null
    private var accuracyMeters: Float? = null
    private var watchConnected = false
    private var watchEnabled = true
    private var rateHits = true
    private var simulating = false
    private var target: LatLng? = null
    private var targetHoleRef: Int? = null

    private var imageryFor: Pair<Long, Int>? = null
    private var imagery: com.justneel.golfrangefinder.holemap.HoleImagery? = null
    private var locationJob: Job? = null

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
        val round = session.state.value.round ?: return
        val from = simulator.position.value ?: round.position ?: return
        val up = Geo.bearingDegrees(from, upTarget(round, from))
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

    /** The point that is straight up on the map: the next tee while walking to it, otherwise the target on the hole. */
    private fun upTarget(round: RoundState, from: LatLng): LatLng {
        val next = round.nextHole
        return if (round.phase == HolePhase.HoleComplete && next != null) WalkLayout.teePoint(next, from) else HoleLayout.aimPoint(round.currentHole, from)
    }

    // --- Measuring on the map ---

    /** Puts the measuring target at [position], on the hole on the map, or takes it away when [position] is null. */
    fun onTargetChanged(position: LatLng?) {
        target = position
        targetHoleRef = uiStateFlow.value.holeRef
        publish()
    }

    // --- Moving around the course ---

    fun onPreviousHole() = moveViewedHole(-1)

    fun onNextHole() = moveViewedHole(1)

    /** Goes back to the hole being played. */
    fun onBackToCurrentHole() {
        viewedHoleRef = null
        publish()
    }

    private fun moveViewedHole(delta: Int) {
        val round = session.state.value.round ?: return
        val current = round.holes.indexOfFirst { it.ref == (viewedHoleRef ?: round.currentHole.ref) }
        val target = round.holes.getOrNull(current + delta) ?: return
        viewedHoleRef = target.ref.takeIf { it != round.currentHole.ref }
        publish()
    }

    // --- Shots ---

    /** For a swing the watch missed. */
    fun onAddShot() {
        confirmDismissed = false
        session.addManualShot()
    }

    /** Moves on to rating the hit, or, when rating is off in Settings, confirms the shot as a good hit. */
    fun onClubSelected(clubId: String) {
        if (!rateHits) {
            session.confirmShot(clubId, ShotRating.Good)
            resetConfirmation()
            return
        }
        selectedClubId = clubId
        confirmStep = ConfirmStep.Rating
        publish()
    }

    /** Confirms the swing as a shot with the club the player picked, or with the suggested club if they picked none. */
    fun onShotRated(rating: ShotRating) {
        val clubId = selectedClubId ?: uiStateFlow.value.confirm?.suggestedClubId ?: return
        session.confirmShot(clubId, rating)
        resetConfirmation()
    }

    /** Backs out of rating to choose a different club. */
    fun onBackToClubs() {
        confirmStep = ConfirmStep.Club
        publish()
    }

    fun onNotAShot() {
        session.discardPending()
        resetConfirmation()
    }

    /** Closes the sheet and leaves the swing waiting. */
    fun onConfirmDismissed() {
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

    fun onMarkOnGreen() = session.markOnGreen()

    fun onPuttsChanged(delta: Int) {
        putts = ((putts ?: uiStateFlow.value.putts) + delta).coerceIn(0, MAX_PUTTS)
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
        val recorded = uiStateFlow.value.shotsOnHole
        strokeAdjustment = (strokeAdjustment + delta).coerceIn(-recorded, MAX_SHOT_ADJUSTMENT)
        publish()
    }

    fun onSaveHole() = session.finishHole(uiStateFlow.value.putts, strokeAdjustment)

    fun onStartNextHole() = session.startNextHole()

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
            moveSimulatedPlayer(playing.tee)
        }
        // A new hole starts with a clean slate: the map follows the player, and nothing is half-confirmed.
        if (lastPlayedHoleRef != playing.ref) {
            lastPlayedHoleRef = playing.ref
            viewedHoleRef = null
            putts = null
            strokeAdjustment = 0
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            confirmDismissed = false
        }
        // The panel is shown again each time the player gets to the green.
        if (round.phase != lastPhase) {
            lastPhase = round.phase
            greenPanelHidden = false
        }
        val viewed = round.holes.firstOrNull { it.ref == viewedHoleRef } ?: playing
        val viewedIndex = round.holes.indexOfFirst { it.ref == viewed.ref }
        // While walking to the next tee, the map shows the next hole.
        val walkingTo = round.nextHole.takeIf { viewed.ref == playing.ref && round.phase == HolePhase.HoleComplete }
        loadImagery(round.course.osmId, (walkingTo ?: viewed).ref)

        uiStateFlow.value = uiStateFlow.value.copy(
            loading = false,
            hasRound = true,
            hole = viewed,
            holeRef = viewed.ref,
            par = viewed.effectivePar,
            lengthYards = viewed.lengthYards.roundToInt(),
            isCurrentHole = viewed.ref == playing.ref,
            currentHoleRef = playing.ref,
            canGoToPreviousHole = viewedIndex > 0,
            canGoToNextHole = viewedIndex < round.holes.lastIndex,
            phase = round.phase,
            shotsOnHole = round.shots.size,
            lastShotYards = lastShotYards(round),
            position = round.position,
            accuracyMeters = accuracyMeters,
            imagery = imagery.takeIf { imageryFor == round.course.osmId to (walkingTo ?: viewed).ref },
            watchConnected = watchConnected,
            watchEnabled = watchEnabled,
            putts = putts ?: round.puttSuggestion,
            strokeAdjustment = strokeAdjustment,
            greenPanelHidden = greenPanelHidden,
            confirm = buildConfirmState(round),
            nextHoleRef = round.nextHole?.ref,
            nextHole = round.nextHole,
            shots = shotsOnMap(round, viewed.ref),
            measureTarget = target.takeIf { targetHoleRef == viewed.ref },
            simulating = simulating,
            finishedRoundId = sessionState.finishedRoundId,
        )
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
        return shots.map { ShotOnMap(it.from, bag.find(it.clubId)?.shortName ?: it.clubId) }
    }

    private fun lastShotYards(round: RoundState): Int? {
        val last = round.shots.lastOrNull() ?: return null
        // A shot that went almost nowhere, such as one added by hand where the player stood, has nothing to report.
        if (last.distanceYards != null) return last.measuredDistanceYards
        val position = round.position ?: return null
        return Geo.distanceYards(last.from, position).roundToInt().takeIf { it >= Shot.MIN_MEASURED_YARDS }
    }

    private fun buildConfirmState(round: RoundState): ConfirmState? {
        val swing = round.pendingSwings.firstOrNull() ?: return null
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
            pendingCount = round.pendingSwings.size,
            dismissed = confirmDismissed,
        )
    }

    private companion object {
        const val MAX_PUTTS = 9

        /** How many strokes the shots stepper can add to the ones recorded. */
        const val MAX_SHOT_ADJUSTMENT = 20

    }
}
