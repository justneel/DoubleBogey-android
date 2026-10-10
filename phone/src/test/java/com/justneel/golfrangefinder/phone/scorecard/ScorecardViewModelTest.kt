package com.justneel.golfrangefinder.phone.scorecard

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.phone.round.session.SessionState
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.shared.round.RoundState
import com.justneel.golfrangefinder.shared.round.ShotRating
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** The live scorecard: which holes are saved, which is being played, and the totals. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScorecardViewModelTest {
    private val tee = LatLng(37.98, -122.06)
    private fun north(p: LatLng, meters: Double) = LatLng(p.lat + meters / 111_195.0, p.lon)

    private fun hole(ref: Int, lengthMeters: Double, par: Int? = null): Hole {
        val start = tee.copy(lon = tee.lon + ref * 0.01)
        val green = north(start, lengthMeters)
        return Hole(ref, listOf(start, green), green = listOf(green, green, green), par = par)
    }

    // The scorecard gives each hole's par. Without one, the par is unknown, whatever the length.
    private val course = Course(5L, "Test Course", listOf(hole(1, 140.0, par = 3), hole(2, 300.0, par = 4), hole(3, 300.0, par = 4)))
    private val courseWithoutPars = Course(5L, "Test Course", listOf(hole(1, 140.0), hole(2, 300.0), hole(3, 300.0)))

    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionState = MutableStateFlow(SessionState())
    private val session = mockk<RoundSession>(relaxed = true).also { every { it.state } returns sessionState }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun round(startingHole: Int = 1, on: Course = course): RoundState =
        RoundEngine.start(on, startingHole, "r1", 0L).also { sessionState.value = SessionState(round = it) }

    private fun update(change: (RoundState) -> RoundState) {
        sessionState.value = SessionState(round = change(sessionState.value.round!!))
    }

    /** Plays the current hole with [shots] shots and [putts] putts, leaving it saved. */
    private fun saveHole(shots: Int, putts: Int) = update { state ->
        var s = state
        repeat(shots) { n -> s = RoundEngine.addShot(s, "driver", ShotRating.Good, tee, 1_000L + n) }
        RoundEngine.finishHole(s, putts)
    }

    @Test
    fun aRoundJustStartedHasNothingScoredAndTheFirstHoleIsCurrent() = runTest(dispatcher) {
        round()
        val state = ScorecardViewModel(session).uiState.value

        assertThat(state.hasRound).isTrue()
        assertThat(state.courseName).isEqualTo("Test Course")
        assertThat(state.rows.map { it.status }).containsExactly(HoleStatus.Current, HoleStatus.Upcoming, HoleStatus.Upcoming).inOrder()
        assertThat(state.rows.map { it.par }).containsExactly(3, 4, 4).inOrder()
        assertThat(state.strokes).isEqualTo(0)
        assertThat(state.holesPlayed).isEqualTo(0)
    }

    @Test
    fun aSavedHoleCountsTowardTheTotalsAndTheNextIsCurrentAtOnce() = runTest(dispatcher) {
        round()
        val viewModel = ScorecardViewModel(session)

        saveHole(shots = 2, putts = 2)

        val state = viewModel.uiState.value
        assertThat(state.rows.first().status).isEqualTo(HoleStatus.Played)
        assertThat(state.rows.first().strokes).isEqualTo(4)
        assertThat(state.rows.first().putts).isEqualTo(2)
        // The next hole starts as soon as a hole is saved.
        assertThat(state.rows.drop(1).map { it.status }).containsExactly(HoleStatus.Current, HoleStatus.Upcoming).inOrder()
        assertThat(state.strokes).isEqualTo(4)
        assertThat(state.putts).isEqualTo(2)
        assertThat(state.scoreToPar).isEqualTo(1)
        assertThat(state.holesPlayed).isEqualTo(1)
    }

    @Test
    fun aCourseWithNoKnownParsShowsNoParsAndNoScoreToPar() = runTest(dispatcher) {
        round(on = courseWithoutPars)
        val viewModel = ScorecardViewModel(session)
        assertThat(viewModel.uiState.value.rows.map { it.par }).containsExactly(null, null, null)

        saveHole(shots = 3, putts = 2)

        val state = viewModel.uiState.value
        assertThat(state.strokes).isEqualTo(5)
        assertThat(state.scoreToPar).isNull()
    }

    @Test
    fun scoresUnderParAreNegative() = runTest(dispatcher) {
        round()
        val viewModel = ScorecardViewModel(session)

        saveHole(shots = 1, putts = 1)

        assertThat(viewModel.uiState.value.scoreToPar).isEqualTo(-1)
    }

    @Test
    fun holesAreListedInTheOrderTheyArePlayed() = runTest(dispatcher) {
        round(startingHole = 2)

        assertThat(ScorecardViewModel(session).uiState.value.rows.map { it.holeRef }).containsExactly(2, 3, 1).inOrder()
    }

    @Test
    fun saysWhenThereIsNoRound() = runTest(dispatcher) {
        val state = ScorecardViewModel(session).uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.hasRound).isFalse()
    }

    @Test
    fun aFinishedRoundIsReportedAndCanBeAcknowledged() = runTest(dispatcher) {
        round()
        val viewModel = ScorecardViewModel(session)

        sessionState.value = SessionState(round = null, finishedRoundId = "r1")
        assertThat(viewModel.uiState.value.finishedRoundId).isEqualTo("r1")

        viewModel.onFinishedHandled()
        verify { session.acknowledgeFinished() }
    }

    @Test
    fun endingTheRoundAsksTheSession() = runTest(dispatcher) {
        round()
        ScorecardViewModel(session).onEndRound()

        verify { session.endRound() }
    }
}
