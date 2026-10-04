package com.justneel.golfrangefinder.phone.round

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.BuildConfig
import com.justneel.golfrangefinder.phone.data.location.LocationSimulator
import com.justneel.golfrangefinder.phone.data.location.PlayerLocationSource
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.phone.sync.WatchConnection
import com.justneel.golfrangefinder.phone.sync.WatchDebugLink
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.ClubStats
import com.justneel.golfrangefinder.shared.round.ClubSuggester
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
    private var accuracyMeters: Float? = null
    private var watchConnected = false

    private var imageryFor: Pair<Long, Int>? = null
    private var imagery: com.justneel.golfrangefinder.holemap.HoleImagery? = null
    private var locationJob: Job? = null
    private var simulatedFraction = 0f

    init {
        viewModelScope.launch {
            bag = clubBagRepository.bag.first()
            stats = ClubStats.compute(roundRepository.all().flatMap { it.allShots })
            session.resume()
            publish()
            session.state.onEach { publish() }.launchIn(this)
            watchConnection.connected().onEach { watchConnected = it; publish() }.launchIn(this)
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

    /** Puts the virtual player [fraction] of the way along the hole being played, on this phone and on the watch. */
    fun onSimulateAt(fraction: Float) {
        val hole = session.state.value.round?.currentHole ?: return
        simulatedFraction = fraction.coerceIn(0f, 1f)
        moveSimulatedPlayer(Geo.pointAlong(hole.line, simulatedFraction.toDouble()))
    }

    /** Makes the watch's virtual player swing. */
    fun onSimulateSwing() {
        viewModelScope.launch { watchDebugLink.sendSwing() }
    }

    /** Goes back to the phone's GPS. The watch keeps its last simulated position. */
    fun onSimulationStopped() {
        simulator.stop()
        publish()
    }

    private fun moveSimulatedPlayer(position: LatLng) {
        simulator.moveTo(position)
        viewModelScope.launch { watchDebugLink.sendPosition(position) }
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

    fun onClubSelected(clubId: String) {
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

    fun onSaveHole() = session.finishHole(uiStateFlow.value.putts)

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
        // A new hole starts with a clean slate: the map follows the player, and nothing is half-confirmed.
        if (lastPlayedHoleRef != playing.ref) {
            val newRound = lastPlayedHoleRef == null
            lastPlayedHoleRef = playing.ref
            // A virtual player moves to the new tee with the round. Moving publishes again, so this runs after the ref is set.
            if (!newRound && simulator.position.value != null) {
                simulatedFraction = 0f
                moveSimulatedPlayer(playing.tee)
            }
            viewedHoleRef = null
            putts = null
            confirmStep = ConfirmStep.Club
            selectedClubId = null
            confirmDismissed = false
        }
        val viewed = round.holes.firstOrNull { it.ref == viewedHoleRef } ?: playing
        val viewedIndex = round.holes.indexOfFirst { it.ref == viewed.ref }
        loadImagery(round.course.osmId, viewed.ref)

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
            imagery = imagery.takeIf { imageryFor == round.course.osmId to viewed.ref },
            watchConnected = watchConnected,
            putts = putts ?: round.puttSuggestion,
            confirm = buildConfirmState(round),
            nextHoleRef = round.nextHole?.ref,
            simulation = if (BuildConfig.DEBUG) SimulationState(active = simulator.position.value != null, fraction = simulatedFraction) else null,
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
    }
}
