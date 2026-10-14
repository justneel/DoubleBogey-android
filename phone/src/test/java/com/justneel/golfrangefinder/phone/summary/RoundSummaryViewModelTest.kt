package com.justneel.golfrangefinder.phone.summary

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.health.ExerciseResults
import com.justneel.golfrangefinder.shared.exercise.ExerciseSummary
import kotlinx.coroutines.flow.flowOf
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** The summary of a finished round. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundSummaryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun shot(hole: Int, stroke: Int, club: String, yards: Int?) =
        Shot(hole, stroke, club, ShotRating.Good, LatLng(0.0, 0.0), 0L, yards)

    private val round = Round(
        id = "r1", courseId = 5L, courseName = "Test Course", startedAtMs = 1_000_000L, finishedAtMs = 1_000_000L + 132 * 60_000L,
        holes = listOf(
            HoleScore(1, listOf(shot(1, 1, "driver", 245), shot(1, 2, "8i", 120)), putts = 2, par = 4),
            HoleScore(2, listOf(shot(2, 1, "driver", 262), shot(2, 2, "7i", null)), putts = 1, par = 3),
            HoleScore(3, listOf(shot(3, 1, "driver", 230), shot(3, 2, "8i", 130), shot(3, 3, "7i", 150)), putts = 3, par = 4),
        ),
    )

    private fun viewModel(saved: Round? = round, bag: ClubBag = ClubBag.Default, exercise: ExerciseSummary? = null) = RoundSummaryViewModel(
        savedStateHandle = SavedStateHandle(mapOf<String, Any>("roundId" to "r1")),
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) = Unit
            override suspend fun get(id: String) = saved?.takeIf { it.id == id }
            override suspend fun all() = listOfNotNull(saved)
            override suspend fun delete(id: String) = Unit
        },
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = MutableStateFlow(bag)
            override suspend fun save(bag: ClubBag) = Unit
        },
        exerciseResults = object : ExerciseResults {
            override suspend fun save(summary: ExerciseSummary) = Unit
            override suspend fun delete(roundId: String) = Unit
            override fun observe(roundId: String): Flow<ExerciseSummary?> = flowOf(exercise)
        },
    )

    @Test
    fun summarizesTheScoreAgainstPar() = runTest(dispatcher) {
        val state = viewModel().uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.courseName).isEqualTo("Test Course")
        // 4 + 3 + 6 strokes against pars of 4 + 3 + 4.
        assertThat(state.strokes).isEqualTo(13)
        assertThat(state.scoreToPar).isEqualTo(2)
        assertThat(state.holes.map { it.strokes }).containsExactly(4, 3, 6).inOrder()
        assertThat(state.holes.map { it.par }).containsExactly(4, 3, 4).inOrder()
    }

    @Test
    fun countsPuttsAndFindsTheLongestShot() = runTest(dispatcher) {
        val state = viewModel().uiState.value

        assertThat(state.putts).isEqualTo(6)
        assertThat(state.puttsPerHole).isEqualTo(2.0)
        assertThat(state.longest).isEqualTo(LongestShot(262, "Driver", holeRef = 2))
    }

    @Test
    fun listsTheClubsUsedMostWithTheirAverageDistance() = runTest(dispatcher) {
        val clubs = viewModel().uiState.value.clubs

        assertThat(clubs.map { it.clubName }).containsExactly("Driver", "8 Iron", "7 Iron").inOrder()
        assertThat(clubs.first()).isEqualTo(ClubUse("Driver", shots = 3, averageYards = 246))
        // The 7 iron went unmeasured on one shot. The average uses the shots that were measured.
        assertThat(clubs.last().averageYards).isEqualTo(150)
    }

    @Test
    fun aShotThatWentNowhereIsNotTheLongestOrPartOfAnAverage() = runTest(dispatcher) {
        val nowhere = round.copy(holes = listOf(HoleScore(1, listOf(shot(1, 1, "driver", 0), shot(1, 2, "driver", 4)), putts = 2, par = 4)))

        val state = viewModel(saved = nowhere).uiState.value

        assertThat(state.longest).isNull()
        assertThat(state.clubs.single().shots).isEqualTo(2)
        assertThat(state.clubs.single().averageYards).isNull()
    }

    @Test
    fun aRoundUnderAMinuteHasNoDuration() = runTest(dispatcher) {
        val quick = round.copy(finishedAtMs = round.startedAtMs + 30_000L)

        assertThat(viewModel(saved = quick).uiState.value.durationMinutes).isNull()
    }

    @Test
    fun reportsHowLongTheRoundTook() = runTest(dispatcher) {
        assertThat(viewModel().uiState.value.durationMinutes).isEqualTo(132)
    }

    @Test
    fun aClubSinceRemovedFromTheBagStillGetsItsName() = runTest(dispatcher) {
        val bagWithoutDriver = ClubBag(ClubBag.Default.clubs.filter { it.id != "driver" })

        val clubs = viewModel(bag = bagWithoutDriver).uiState.value.clubs

        assertThat(clubs.first().clubName).isEqualTo("Driver")
    }

    @Test
    fun aRoundSavedWithoutParsHasNoScoreAgainstPar() = runTest(dispatcher) {
        val withoutPars = round.copy(holes = round.holes.map { it.copy(par = null) })

        assertThat(viewModel(saved = withoutPars).uiState.value.scoreToPar).isNull()
    }

    @Test
    fun countsTheHolesPlayedInParOrBetter() = runTest(dispatcher) {
        // Pars of 4, 3 and 4 against strokes of 4, 3 and 6: two holes at par.
        assertThat(viewModel().uiState.value.parsOrBetter).isEqualTo(2)
    }

    @Test
    fun showsWhatTheWatchMeasured() = runTest(dispatcher) {
        val exercise = ExerciseSummary("r1", 0L, 1L, steps = 11_000L, distanceMeters = 8_046.72)

        val state = viewModel(exercise = exercise).uiState.value

        assertThat(state.exercise?.steps).isEqualTo(11_000L)
        assertThat(state.exercise?.distanceMiles).isWithin(0.001).of(5.0)
    }

    @Test
    fun anExerciseWithNothingMeasuredIsLeftOut() = runTest(dispatcher) {
        assertThat(viewModel(exercise = ExerciseSummary("r1", 0L, 1L)).uiState.value.exercise).isNull()
    }

    @Test
    fun aRoundThatIsNotSavedIsReported() = runTest(dispatcher) {
        val state = viewModel(saved = null).uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.notFound).isTrue()
    }
}
