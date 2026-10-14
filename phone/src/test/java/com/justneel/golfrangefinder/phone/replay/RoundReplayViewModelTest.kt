package com.justneel.golfrangefinder.phone.replay

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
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

/** Playing a saved round back. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundReplayViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val tee = LatLng(37.98, -122.06)
    private fun north(meters: Double) = LatLng(tee.lat + meters / 111_195.0, tee.lon)
    private fun hole(ref: Int) = Hole(ref = ref, line = listOf(tee, north(300.0)), pin = north(300.0))

    private fun shot(hole: Int, stroke: Int, club: String, from: LatLng, to: LatLng?) =
        Shot(hole, stroke, club, ShotRating.Good, from, stroke * 1_000L, to = to)

    private val round = Round(
        id = "r1", courseId = 5L, courseName = "Test Course", startedAtMs = 0L,
        holes = listOf(
            HoleScore(1, listOf(shot(1, 1, "driver", tee, north(200.0)), shot(1, 2, "8i", north(200.0), north(300.0))), putts = 2, par = 4),
            HoleScore(2, listOf(shot(2, 1, "7i", tee, north(150.0))), putts = 2, par = 3),
        ),
    )

    private val course = Course(5L, "Test Course", listOf(hole(1), hole(2)))

    private fun viewModel(saved: Round? = round, courses: List<Course> = listOf(course), downloaded: Course? = null) = RoundReplayViewModel(
        savedStateHandle = SavedStateHandle(mapOf<String, Any>("roundId" to "r1")),
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) = Unit
            override suspend fun get(id: String) = saved?.takeIf { it.id == id }
            override suspend fun all() = listOfNotNull(saved)
            override suspend fun delete(id: String) = Unit
        },
        courseRepository = object : CourseRepository {
            override suspend fun savedCourses() = courses
            override suspend fun get(osmId: Long) = courses.firstOrNull { it.osmId == osmId }
            override suspend fun download(osmId: Long): Course = downloaded ?: error("offline")
            override suspend fun delete(osmId: Long) = Unit
            override suspend fun findNearby(position: LatLng, radiusKm: Double): List<CourseSummaryDto> = emptyList()
            override suspend fun search(text: String): List<CourseSummaryDto> = emptyList()
        },
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = MutableStateFlow(ClubBag.Default)
            override suspend fun save(bag: ClubBag) = Unit
        },
        imageryLoader = object : HoleImageryLoader {
            override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = null
            override suspend fun overview(courseId: Long): HoleImagery? = null
            override suspend fun downloadHole(courseId: Long, holeRef: Int): HoleImagery? { downloadedHoles.add(holeRef); return null }
            override suspend fun discardDownloads(courseId: Long) { discarded.add(courseId) }
        },
        applicationScope = kotlinx.coroutines.CoroutineScope(dispatcher),
    )

    private val downloadedHoles: MutableList<Int> = mutableListOf()
    private val discarded: MutableList<Long> = mutableListOf()

    @Test
    fun startsPlayingTheFirstHoleFromItsFirstShot() = runTest(dispatcher) {
        val state = viewModel().uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.holes.map { it.hole.ref }).containsExactly(1, 2).inOrder()
        assertThat(state.playing).isTrue()
        assertThat(state.holeIndex).isEqualTo(0)
        assertThat(state.progress).isEqualTo(0.0)
        assertThat(state.club("driver").name).isEqualTo("Driver")
    }

    @Test
    fun downloadsTheImageOfEachHoleItShowsAndLetsGoOfThemWhenClosed() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onNextHole()

        assertThat(downloadedHoles).containsExactly(1, 2).inOrder()
        viewModel.releaseImagery()
        assertThat(discarded).containsExactly(5L)
    }

    @Test
    fun aRoundThatIsntSavedHasNothingToReplay() = runTest(dispatcher) {
        val state = viewModel(saved = null).uiState.value

        assertThat(state.notFound).isTrue()
    }

    @Test
    fun aMissingCourseIsDownloadedAgain() = runTest(dispatcher) {
        assertThat(viewModel(courses = emptyList(), downloaded = course).uiState.value.holes).hasSize(2)
        assertThat(viewModel(courses = emptyList()).uiState.value.notFound).isTrue()
    }

    @Test
    fun timePassingMovesTheBallOn() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onTick((RoundReplayViewModel.SECONDS_PER_SHOT * 1000).toLong())

        // One shot's time on, the first shot is over and the second under way.
        assertThat(viewModel.uiState.value.progress).isWithin(1e-6).of(1.0)
    }

    @Test
    fun theReplayMovesToTheNextHoleAfterTheFinishedHoleHasBeenOnShow() = runTest(dispatcher) {
        val viewModel = viewModel()
        val hole = viewModel.uiState.value.current!!

        viewModel.onTick(((hole.replay.length + RoundReplayViewModel.FINISHED_HOLD_SHOTS + 0.1) * RoundReplayViewModel.SECONDS_PER_SHOT * 1000).toLong())

        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        assertThat(viewModel.uiState.value.progress).isEqualTo(0.0)
        assertThat(viewModel.uiState.value.playing).isTrue()
    }

    @Test
    fun theReplayStopsAtTheEndOfTheRound() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onHoleSelected(1)

        viewModel.onTick(60_000L)

        val state = viewModel.uiState.value
        assertThat(state.holeIndex).isEqualTo(1)
        assertThat(state.playing).isFalse()
        assertThat(state.holeFinished).isTrue()

        // Playing again starts the round over.
        viewModel.onPlayPause()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(0)
        assertThat(viewModel.uiState.value.playing).isTrue()
    }

    @Test
    fun pausedTimeDoesNotMoveTheBall() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onPlayPause()

        viewModel.onTick(5_000L)

        assertThat(viewModel.uiState.value.progress).isEqualTo(0.0)
    }

    @Test
    fun seekingStaysWithinTheHole() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onSeek(1.5)
        assertThat(viewModel.uiState.value.progress).isEqualTo(1.5)
        viewModel.onSeek(99.0)
        assertThat(viewModel.uiState.value.progress).isEqualTo(2.0)
    }

    @Test
    fun choosingAHoleStartsItAtTheFirstShot() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onSeek(1.5)

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        assertThat(viewModel.uiState.value.progress).isEqualTo(0.0)
        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(0)
    }
}
