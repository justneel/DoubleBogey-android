package com.justneel.golfrangefinder.wear.round

import android.hardware.GeomagneticField
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.holemap.ShotMarker
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.imagery.OVERVIEW_IMAGERY_REF
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.ClubStats
import com.justneel.golfrangefinder.shared.round.ClubSuggester
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.shared.scene.WalkLayout
import com.justneel.golfrangefinder.shared.scene.HoleLayout
import com.justneel.golfrangefinder.shared.scene.SceneFrame
import com.justneel.golfrangefinder.wear.BuildConfig
import com.justneel.golfrangefinder.wear.Routes
import com.justneel.golfrangefinder.wear.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.wear.data.heading.HeadingSource
import com.justneel.golfrangefinder.wear.data.imagery.ImageryRepository
import com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository
import com.justneel.golfrangefinder.wear.data.round.RoundRepository
import com.justneel.golfrangefinder.wear.data.sim.SimulationController
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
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
    private val roundRepository: RoundRepository,
    private val headingSource: HeadingSource,
    private val simulation: SimulationController,
    private val imageryRepository: ImageryRepository,
    private val settingsRepository: WatchSettingsRepository,
) : ViewModel() {

    private val courseId: Long = checkNotNull(savedStateHandle[Routes.ARG_COURSE_ID])
    private val startingHole: Int = savedStateHandle[Routes.ARG_STARTING_HOLE] ?: 1

    private val uiStateFlow = MutableStateFlow(RoundViewState(simulationEnabled = BuildConfig.SIMULATE_SENSORS))
    val uiState: StateFlow<RoundViewState> = uiStateFlow.asStateFlow()

    private var bag: ClubBag = ClubBag.Default
    private var stats: Map<String, ClubStats> = emptyMap()
    private var confirmStep = ConfirmStep.Club
    private var selectedClubId: String? = null
    private var lastHoleRef: Int? = null
    private var arrivedAtTeeOf: Int? = null
    private var backdropFor: Long? = null
    private var rateHits = true

    /** The compass heading, in degrees clockwise from magnetic north. Null until the compass reports one. */
    private var magneticHeading: Float? = null
    /** The holes whose images are on screen, so they're loaded again only when the hole changes or its image arrives. */
    private var imageryFor: Triple<Long, Int, Int?>? = null

    init {
        viewModelScope.launch {
            bag = clubBagRepository.bag.first()
            stats = ClubStats.compute(roundRepository.all().flatMap { it.allShots })
            beginOrResume()
            session.state.onEach { publish() }.launchIn(this)
            settingsRepository.settings.onEach { rateHits = it.rateHits }.launchIn(this)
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
        if (BuildConfig.SIMULATE_SENSORS) {
            session.state.first { it.round != null }.round?.let { if (simulation.position.value == null) simulation.teleport(it.position ?: it.currentHole.tee) }
        }
    }

    // --- Confirming a shot ---

    /** Moves on to rating the hit, or, when the phone's Settings turn rating off, confirms the shot as a good hit. */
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

    fun onShotRated(rating: ShotRating) {
        val clubId = selectedClubId ?: return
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

    /** For a swing the watch missed. */
    fun onAddShot() = session.addManualShot()

    private fun resetConfirmation() {
        confirmStep = ConfirmStep.Club
        selectedClubId = null
        publish()
    }

    // --- Green and next hole ---

    fun onMarkOnGreen() = session.markOnGreen()

    /** Saves the hole. [strokeAdjustment] is the shots the player added to, or took off, the ones the watch recorded. */
    fun onPuttsConfirmed(putts: Int, strokeAdjustment: Int = 0) = session.finishHole(putts, strokeAdjustment)

    /** For a player who is on a later hole than the round thinks: moves the round on to the next hole. */
    fun onNextHole() {
        val next = session.state.value.round?.nextHole ?: return
        session.goToHole(next.ref)
    }

    /** Sets the score of an earlier hole, or enters one that was skipped. */
    fun onEditScore(holeRef: Int, shots: Int, putts: Int) = session.editHoleScore(holeRef, shots, putts)

    /** Called once the summary has been shown. */
    fun onSummaryShown() = session.acknowledgeFinished()

    // --- Debug simulation ---

    /** Hits the virtual ball [yards] toward the target and walks the virtual player to it. */
    fun simulateHit(yards: Int) {
        val current = session.state.value.round ?: return
        val here = current.position ?: return
        val hole = current.currentHole
        val target = hole.doglegs().firstOrNull { Geo.distanceMeters(here, it) > 20 }
            ?: hole.green?.let(Geo::centroid) ?: hole.line.last()
        val bearing = Geo.bearingDegrees(here, target)
        val landing = Geo.destination(here, bearing, yards / Geo.metersToYards(1.0))
        simulation.face(bearing.toFloat())
        simulation.swing()
        viewModelScope.launch {
            delay(SIMULATED_FLIGHT_MS)
            simulation.teleport(landing)
        }
    }

    fun simulateWalkToGreen() {
        val hole = session.state.value.round?.currentHole ?: return
        simulation.teleport(hole.pin ?: hole.green?.let(Geo::centroid) ?: hole.line.last())
    }

    fun simulateWalkToTee() {
        val hole = session.state.value.round?.currentHole ?: return
        simulation.teleport(hole.tee)
    }

    // --- Compass ---

    /** Only the walk to the next tee uses the heading, so other screens aren't redrawn for it. A turn of a few degrees is ignored as sensor noise. */
    private fun onHeading(heading: Float) {
        val previous = magneticHeading
        if (previous != null && abs(Geo.angleDeltaDegrees(previous.toDouble(), heading.toDouble())) < HEADING_NOISE_DEGREES) return
        magneticHeading = heading
        if (uiStateFlow.value.nextTee != null) publish()
    }

    /** The compass points to magnetic north. Maps use true north, so add the local declination. */
    private fun trueHeading(position: LatLng): Double? {
        val magnetic = magneticHeading ?: return null
        val declination = GeomagneticField(position.lat.toFloat(), position.lon.toFloat(), 0f, System.currentTimeMillis()).declination
        return ((magnetic + declination + 360f) % 360f).toDouble()
    }

    // --- State plumbing ---

    private fun publish() {
        val sessionState = session.state.value
        val state = sessionState.round
        if (state == null) {
            uiStateFlow.value = uiStateFlow.value.copy(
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
        }
        val hole = state.currentHole
        val position = state.position
        val scene = position?.let {
            HoleLayout.build(
                hole, it,
                accuracyMeters = sessionState.accuracyMeters?.toDouble(),
                // Near the green, the map goes back to the hole's own direction instead of turning to face the green, and
                // a shot just behind the player stays on the map.
                holdDirectionNearGreen = true,
                alsoShow = state.shots.map { shot -> Geo.pullToward(it, shot.from, SHOT_ROOM_METERS) },
                // After the first shot, a line of text curves along the bottom edge, so the map ends higher.
                frame = if (state.shots.isEmpty()) SceneFrame.Watch else SceneFrame.Watch.copy(mapBottom = MAP_BOTTOM_WITH_SHOT_LINE),
            )
        }
        uiStateFlow.value = uiStateFlow.value.copy(
            loading = false,
            error = sessionState.error,
            phase = state.phase,
            holeRef = hole.ref,
            holeLengthYards = hole.lengthYards.roundToInt(),
            holePar = hole.effectivePar,
            shots = state.shots.size,
            scene = scene,
            shotMarkers = scene?.let { s -> state.shots.map { shot -> ShotMarker(s.placement.toScreen(shot.from), bag.find(shot.clubId)?.shortName ?: shot.clubId) } }.orEmpty(),
            lastShotYards = lastShotYards(state),
            confirm = buildConfirmState(state),
            puttSuggestion = state.puttSuggestion,
            nextTee = buildNextTee(state, sessionState.accuracyMeters),
            scorecard = scorecardOf(state),
            canSkipHole = state.nextHole != null,
            hasGpsFix = sessionState.hasGpsFix,
            finishedRoundId = sessionState.finishedRoundId,
        )
    }

    /**
     * How far the last shot went. It's final once the next shot starts. Until then it's the distance from
     * where the player hit to where they stand now, which grows as they walk to the ball.
     */
    private fun lastShotYards(state: RoundState): Int? {
        val last = state.shots.lastOrNull() ?: return null
        last.distanceYards?.let { return it }
        val position = state.position ?: return null
        return Geo.distanceYards(last.from, position).roundToInt().takeIf { it >= MIN_SHOT_YARDS_TO_SHOW }
    }

    /** Loads the images of the hole being played and the next one, whenever those holes change. */
    private fun loadImagery(state: RoundState) {
        loadBackdrop(state.course.osmId)
        val key = Triple(state.course.osmId, state.currentHole.ref, state.nextHole?.ref)
        if (imageryFor == key) return
        imageryFor = key
        viewModelScope.launch {
            val current = imageryRepository.forHole(key.first, key.second)
            val next = key.third?.let { imageryRepository.forHole(key.first, it) }
            if (imageryFor == key) uiStateFlow.value = uiStateFlow.value.copy(imagery = current, nextImagery = next)
        }
    }

    /** Loads the image of the whole course the phone sent, once for each course. It arrives after the round starts. */
    private fun loadBackdrop(courseId: Long) {
        if (backdropFor == courseId) return
        backdropFor = courseId
        viewModelScope.launch {
            val loaded = imageryRepository.forHole(courseId, OVERVIEW_IMAGERY_REF)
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
                par = hole.effectivePar,
                shots = score?.let { it.shots.size + it.strokeAdjustment },
                putts = score?.putts,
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
    private fun buildNextTee(state: RoundState, accuracyMeters: Float?): NextTeeState? {
        val position = state.position ?: return null
        val hole = state.currentHole
        if (state.phase == HolePhase.Playing && Geo.distanceMeters(position, WalkLayout.teePoint(hole, position)) <= RoundEngine.ARRIVE_AT_TEE_METERS) {
            arrivedAtTeeOf = hole.ref
        }
        if (arrivedAtTeeOf == hole.ref || !RoundEngine.isWalkingToTee(state)) return null
        return NextTeeState(
            holeRef = hole.ref,
            par = hole.effectivePar,
            scene = WalkLayout.build(hole, position, accuracyMeters?.toDouble(), headingDegrees = trueHeading(position)),
        )
    }

    private fun buildConfirmState(state: RoundState): ConfirmState? {
        val swing = state.pendingSwings.firstOrNull() ?: return null
        val hole = state.currentHole
        val distance = Geo.distanceYards(swing.position, hole.green?.let(Geo::centroid) ?: hole.line.last())
        return ConfirmState(
            step = confirmStep,
            clubs = bag.clubs.map { ClubOption(it.id, it.name, it.shortName) },
            suggestedClubId = ClubSuggester.suggest(bag, stats, distance.roundToInt())?.id,
            selectedClub = bag.find(selectedClubId ?: "")?.let { ClubOption(it.id, it.name, it.shortName) },
            pendingCount = state.pendingSwings.size,
        )
    }

    private companion object {
        const val SIMULATED_FLIGHT_MS = 1_500L

        /** The map makes room for a shot this far behind the player, and no farther, so it keeps zooming in as they walk to the green. */
        const val SHOT_ROOM_METERS = 25.0
        const val HEADING_NOISE_DEGREES = 3.0
        const val MAP_BOTTOM_WITH_SHOT_LINE = 160.0

        /** Below this, the player is still standing at the spot they hit from. */
        const val MIN_SHOT_YARDS_TO_SHOW = 10
    }
}
