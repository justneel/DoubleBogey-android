package com.justneel.golfrangefinder.phone.round

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.data.location.LocationSimulator
import com.justneel.golfrangefinder.phone.data.location.PlayerLocation
import com.justneel.golfrangefinder.phone.data.location.PlayerLocationSource
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.phone.round.session.SessionState
import com.justneel.golfrangefinder.phone.sync.WatchConnection
import com.justneel.golfrangefinder.phone.sync.WatchDebugLink
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.Geo
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.imagery.ImageBounds
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.HolePhase
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.ShotRating
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What the round screen shows, and what its buttons ask the round to do. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundViewModelTest {
    private val tee = LatLng(37.98, -122.06)
    private fun north(p: LatLng, meters: Double) = LatLng(p.lat + meters / 111_195.0, p.lon)

    private fun hole(ref: Int, lengthMeters: Double = 300.0): Hole {
        val start = tee.copy(lon = tee.lon + ref * 0.01)
        val green = north(start, lengthMeters)
        return Hole(
            ref = ref,
            line = listOf(start, green),
            green = listOf(
                green.copy(lon = green.lon - 0.0001), green.copy(lon = green.lon + 0.0001),
                north(green, 15.0).copy(lon = green.lon + 0.0001), north(green, 15.0).copy(lon = green.lon - 0.0001),
            ),
        )
    }

    private val course = Course(5L, "Test Course", listOf(hole(1), hole(2), hole(3)))

    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionState = MutableStateFlow(SessionState())
    private val session = mockk<RoundSession>(relaxed = true).also {
        io.mockk.every { it.state } returns sessionState
        coEvery { it.resume() } returns true
    }
    private val locations = MutableSharedFlow<PlayerLocation>(extraBufferCapacity = 8)
    private val connection = MutableStateFlow(false)
    private val savedRounds = mutableListOf<Round>()
    private val images = mutableMapOf<Pair<Long, Int>, HoleImagery>()
    private val simulator = LocationSimulator()
    private val sentPositions = mutableListOf<LatLng>()
    private var swingsSent = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = RoundViewModel(
        session = session,
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = MutableStateFlow(ClubBag.Default)
            override suspend fun save(bag: ClubBag) = Unit
        },
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) { savedRounds += round }
            override suspend fun get(id: String) = savedRounds.firstOrNull { it.id == id }
            override suspend fun all() = savedRounds.toList()
        },
        imageryLoader = object : HoleImageryLoader {
            override suspend fun forHole(courseId: Long, holeRef: Int) = images[courseId to holeRef]
        },
        locationSource = object : PlayerLocationSource { override fun locations() = locations },
        watchConnection = object : WatchConnection { override fun connected() = connection },
        simulator = simulator,
        watchDebugLink = object : WatchDebugLink {
            override suspend fun sendPosition(position: LatLng) { sentPositions += position }
            override suspend fun sendSwing() { swingsSent++ }
        },
    )

    private fun startRound(startingHole: Int = 1): RoundState =
        RoundEngine.start(course, startingHole, "r1", 0L).also { sessionState.value = SessionState(round = it) }

    private fun update(change: (RoundState) -> RoundState) {
        sessionState.value = SessionState(round = change(sessionState.value.round!!))
    }

    private fun imagery() = HoleImagery(mockk(relaxed = true), ImageBounds(0.0, 0.0, 1.0, 1.0, 1, 1))

    @Test
    fun showsTheHoleBeingPlayed() = runTest(dispatcher) {
        startRound(startingHole = 2)
        val state = createViewModel().uiState.value

        assertThat(state.hasRound).isTrue()
        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.isCurrentHole).isTrue()
        assertThat(state.par).isEqualTo(4)
        assertThat(state.lengthYards).isEqualTo(328)
        // Starting on hole 2 plays 2, 3, 1.
        assertThat(state.nextHoleRef).isEqualTo(3)
        assertThat(state.canGoToPreviousHole).isFalse()
        assertThat(state.canGoToNextHole).isTrue()
    }

    @Test
    fun saysWhenThereIsNoRound() = runTest(dispatcher) {
        val state = createViewModel().uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.hasRound).isFalse()
    }

    @Test
    fun theWatchConnectionAndTheGpsFixAreShown() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.watchConnected).isFalse()

        connection.value = true
        locations.emit(PlayerLocation(tee, accuracyMeters = 6f, timestampMs = 1L))

        assertThat(viewModel.uiState.value.watchConnected).isTrue()
        assertThat(viewModel.uiState.value.accuracyMeters).isEqualTo(6f)
        verify { session.onPosition(tee) }
    }

    @Test
    fun theMapCanLookAtOtherHolesAndComeBack() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.isCurrentHole).isFalse()
        assertThat(viewModel.uiState.value.currentHoleRef).isEqualTo(1)
        assertThat(viewModel.uiState.value.canGoToPreviousHole).isTrue()

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(3)
        assertThat(viewModel.uiState.value.canGoToNextHole).isFalse()

        viewModel.onBackToCurrentHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(1)
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
    }

    @Test
    fun lookingBackToThePlayedHoleCountsAsFollowingIt() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        viewModel.onNextHole()

        viewModel.onPreviousHole()

        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
    }

    @Test
    fun theMapFollowsThePlayerToTheNextHole() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        viewModel.onNextHole()

        update { RoundEngine.advanceToNextHole(RoundEngine.finishHole(RoundEngine.markOnGreen(it), putts = 2)) }

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
    }

    @Test
    fun theImageOfTheHoleOnTheMapIsLoaded() = runTest(dispatcher) {
        val first = imagery().also { images[5L to 1] = it }
        val second = imagery().also { images[5L to 2] = it }
        startRound()
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(first)

        viewModel.onNextHole()

        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(second)
    }

    @Test
    fun aHoleWithoutAnImageHasNone() = runTest(dispatcher) {
        startRound()

        assertThat(createViewModel().uiState.value.imagery).isNull()
    }

    @Test
    fun aDetectedSwingAsksForTheClubThenTheRating() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.confirm).isNull()

        update { RoundEngine.onSwingDetected(it, tee, 1_000L) }
        val club = viewModel.uiState.value.confirm!!
        assertThat(club.step).isEqualTo(ConfirmStep.Club)
        assertThat(club.strokeNumber).isEqualTo(1)
        assertThat(club.clubs).hasSize(12)
        assertThat(club.yardsToPin).isGreaterThan(300)

        viewModel.onClubSelected("driver")
        val rating = viewModel.uiState.value.confirm!!
        assertThat(rating.step).isEqualTo(ConfirmStep.Rating)
        assertThat(rating.selectedClub?.name).isEqualTo("Driver")

        viewModel.onShotRated(ShotRating.Good)
        verify { session.confirmShot("driver", ShotRating.Good) }
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Club)
    }

    @Test
    fun ratingUsesTheSuggestedClubWhenNoneWasPicked() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.onSwingDetected(it, north(tee.copy(lon = tee.lon + 0.01), 170.0), 1_000L) }

        viewModel.onShotRated(ShotRating.Good)

        verify { session.confirmShot("7i", ShotRating.Good) }
    }

    @Test
    fun aPickedClubWinsOverTheSuggestion() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.onSwingDetected(it, north(tee.copy(lon = tee.lon + 0.01), 170.0), 1_000L) }
        viewModel.onClubSelected("pw")

        viewModel.onShotRated(ShotRating.Bad)

        verify { session.confirmShot("pw", ShotRating.Bad) }
    }

    @Test
    fun ratingDoesNothingWithoutASwing() = runTest(dispatcher) {
        startRound()

        createViewModel().onShotRated(ShotRating.Good)

        verify(exactly = 0) { session.confirmShot(any(), any()) }
    }

    @Test
    fun theSuggestedClubFitsTheDistanceToThePin() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        // The green's center is about 7.5 m past the hole's end. A swing 137.5 m short of it is about 150 yards out.
        update { RoundEngine.onSwingDetected(it, north(tee.copy(lon = tee.lon + 0.01), 170.0), 1_000L) }

        assertThat(viewModel.uiState.value.confirm?.suggestedClubId).isEqualTo("7i")
    }

    @Test
    fun aSwingCanBeSetAsideAndConfirmedLater() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.onSwingDetected(it, tee, 1_000L) }

        viewModel.onConfirmDismissed()
        assertThat(viewModel.uiState.value.confirm?.dismissed).isTrue()

        viewModel.onConfirmReopened()
        assertThat(viewModel.uiState.value.confirm?.dismissed).isFalse()
    }

    @Test
    fun notAShotDiscardsTheSwing() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.onSwingDetected(it, tee, 1_000L) }
        viewModel.onClubSelected("7i")

        viewModel.onNotAShot()

        verify { session.discardPending() }
        assertThat(viewModel.uiState.value.confirm?.selectedClub).isNull()
    }

    @Test
    fun anAddedShotAsksTheSession() = runTest(dispatcher) {
        startRound()
        createViewModel().onAddShot()

        verify { session.addManualShot() }
    }

    @Test
    fun onTheGreenTheStepperStartsAtTheSuggestionAndStaysBetweenZeroAndNine() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.markOnGreen(it) }
        assertThat(viewModel.uiState.value.phase).isEqualTo(HolePhase.OnGreen)
        assertThat(viewModel.uiState.value.putts).isEqualTo(2)

        viewModel.onPuttsChanged(1)
        assertThat(viewModel.uiState.value.putts).isEqualTo(3)

        repeat(12) { viewModel.onPuttsChanged(-1) }
        assertThat(viewModel.uiState.value.putts).isEqualTo(0)
        repeat(12) { viewModel.onPuttsChanged(1) }
        assertThat(viewModel.uiState.value.putts).isEqualTo(9)
    }

    @Test
    fun savingTheHoleScoresTheShownPutts() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.markOnGreen(it) }
        viewModel.onPuttsChanged(1)

        viewModel.onSaveHole()

        verify { session.finishHole(3) }
    }

    @Test
    fun theScoreIncludesTheConfirmedShots() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.confirmShot(RoundEngine.onSwingDetected(it, tee, 1_000L), "driver", ShotRating.Good) }
        update { RoundEngine.markOnGreen(it) }

        assertThat(viewModel.uiState.value.shotsOnHole).isEqualTo(1)
        assertThat(viewModel.uiState.value.holeStrokes).isEqualTo(3)
        assertThat(viewModel.uiState.value.strokeNumber).isEqualTo(2)
    }

    @Test
    fun puttsStartOverOnTheNextHole() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.markOnGreen(it) }
        viewModel.onPuttsChanged(3)

        update { RoundEngine.advanceToNextHole(RoundEngine.finishHole(it, putts = 6)) }

        // The suggestion is the round's average, and never more than 4.
        assertThat(viewModel.uiState.value.putts).isEqualTo(4)
    }

    @Test
    fun theLastShotGrowsAsThePlayerWalksToTheBall() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        update { RoundEngine.confirmShot(RoundEngine.onSwingDetected(it, tee.copy(lon = tee.lon + 0.01), 1_000L), "driver", ShotRating.Good) }
        assertThat(viewModel.uiState.value.lastShotYards).isNull()

        update { RoundEngine.onPosition(it, north(tee.copy(lon = tee.lon + 0.01), 200.0)) }

        assertThat(viewModel.uiState.value.lastShotYards).isEqualTo(219)
    }

    @Test
    fun aShotThatWentNowhereReportsNoDistance() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        // A shot added by hand where the player stands, then the player marks the green in the same spot.
        update { RoundEngine.confirmShot(RoundEngine.onSwingDetected(it, tee, 1_000L), "driver", ShotRating.Good) }
        update { RoundEngine.onPosition(it, tee) }
        update { RoundEngine.markOnGreen(it) }

        assertThat(viewModel.uiState.value.lastShotYards).isNull()
    }

    @Test
    fun theHoleAfterTheLastOneIsNull() = runTest(dispatcher) {
        startRound(startingHole = 3)
        // Starting on 3 plays 3, 1, 2. Hole 2 is last.
        val viewModel = createViewModel()
        viewModel.onNextHole()
        viewModel.onNextHole()

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.canGoToNextHole).isFalse()
    }

    @Test
    fun endingTheRoundAsksTheSession() = runTest(dispatcher) {
        startRound()
        createViewModel().onEndRound()

        verify { session.endRound() }
    }

    @Test
    fun aFinishedRoundIsReportedOnceAndThenForgotten() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        sessionState.value = SessionState(round = null, finishedRoundId = "r1")
        assertThat(viewModel.uiState.value.hasRound).isFalse()
        assertThat(viewModel.uiState.value.finishedRoundId).isEqualTo("r1")

        viewModel.onFinishedHandled()
        verify { session.acknowledgeFinished() }
    }

    @Test
    fun simulatingMovesThePlayerAlongTheHoleOnBothDevices() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        viewModel.onSimulateAt(0.5f)

        val halfway = Geo.pointAlong(course.holes[0].line, 0.5)
        assertThat(simulator.position.value).isEqualTo(halfway)
        assertThat(sentPositions).containsExactly(halfway)
        assertThat(viewModel.uiState.value.simulation).isEqualTo(SimulationState(active = true, fraction = 0.5f))
    }

    @Test
    fun stoppingTheSimulationGoesBackToTheGps() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        viewModel.onSimulateAt(0.5f)

        viewModel.onSimulationStopped()

        assertThat(simulator.position.value).isNull()
        assertThat(viewModel.uiState.value.simulation?.active).isFalse()
    }

    @Test
    fun aSimulatedSwingGoesToTheWatch() = runTest(dispatcher) {
        startRound()
        createViewModel().onSimulateSwing()

        assertThat(swingsSent).isEqualTo(1)
    }

    @Test
    fun theSimulatedPlayerFollowsTheRoundToTheNextTee() = runTest(dispatcher) {
        val round = startRound()
        val viewModel = createViewModel()
        viewModel.onSimulateAt(1f)
        sentPositions.clear()

        update { RoundEngine.advanceToNextHole(RoundEngine.finishHole(round, putts = 2)) }

        assertThat(simulator.position.value).isEqualTo(course.holes[1].tee)
        assertThat(sentPositions).containsExactly(course.holes[1].tee)
        assertThat(viewModel.uiState.value.simulation?.fraction).isEqualTo(0f)
    }

    @Test
    fun theGpsIsUntouchedUntilTheSimulationStarts() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        assertThat(viewModel.uiState.value.simulation?.active).isFalse()
        assertThat(sentPositions).isEmpty()
    }
}
