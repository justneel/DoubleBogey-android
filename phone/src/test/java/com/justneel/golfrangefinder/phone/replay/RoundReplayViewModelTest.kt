package com.justneel.golfrangefinder.phone.replay

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.holemap.HoleImagery
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.course.HoleImageryLoader
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettings
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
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

    private fun viewModel(saved: Round? = round, courses: List<Course> = listOf(course), downloaded: Course? = null, startHole: Int? = null, rateHits: Boolean = true, loader: HoleImageryLoader? = null) = RoundReplayViewModel(
        savedStateHandle = SavedStateHandle(listOfNotNull<Pair<String, Any>>("roundId" to "r1", startHole?.let { "holeRef" to it }).toMap()),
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
        imageryLoader = loader ?: object : HoleImageryLoader {
            override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = null
            override suspend fun overview(courseId: Long): HoleImagery? = null
            override suspend fun downloadHole(courseId: Long, holeRef: Int): HoleImagery? { downloadedHoles.add(holeRef); return null }
            override suspend fun discardDownloads(courseId: Long) { discarded.add(courseId) }
        },
        appSettings = object : AppSettingsRepository {
            override val settings: Flow<AppSettings> = MutableStateFlow(AppSettings(rateHits = rateHits))
            override suspend fun save(settings: AppSettings) = Unit
        },
        applicationScope = kotlinx.coroutines.CoroutineScope(dispatcher),
    )

    private val downloadedHoles: MutableList<Int> = mutableListOf()
    private val discarded: MutableList<Long> = mutableListOf()

    @Test
    fun opensAtTheFirstHoleByDefault() = runTest(dispatcher) {
        val state = viewModel().uiState.value

        assertThat(state.loading).isFalse()
        assertThat(state.holes.map { it.hole.ref }).containsExactly(1, 2).inOrder()
        assertThat(state.holeIndex).isEqualTo(0)
        assertThat(state.club("driver").name).isEqualTo("Driver")
    }

    @Test
    fun opensAtTheHoleThatWasChosen() = runTest(dispatcher) {
        val viewModel = viewModel(startHole = 2)

        assertThat(viewModel.uiState.value.current!!.hole.ref).isEqualTo(2)
        assertThat(downloadedHoles.first()).isEqualTo(2)
    }

    @Test
    fun downloadsTheImageOfEachHoleItShowsAndLetsGoOfThemWhenClosed() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onNextHole()

        // The first hole's picture, then the next one's, which is also fetched ahead of time.
        assertThat(downloadedHoles.toSet()).containsExactly(1, 2)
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
    fun dotsFollowTheSettingForRatingHits() = runTest(dispatcher) {
        assertThat(viewModel(rateHits = true).uiState.value.rateHits).isTrue()
        assertThat(viewModel(rateHits = false).uiState.value.rateHits).isFalse()
    }

    private fun viewModelWithSlowImagery(gate: kotlinx.coroutines.CompletableDeferred<HoleImagery?>) = viewModel(
        loader = object : HoleImageryLoader {
            override suspend fun forHole(courseId: Long, holeRef: Int): HoleImagery? = null
            override suspend fun overview(courseId: Long): HoleImagery? = null
            override suspend fun downloadHole(courseId: Long, holeRef: Int): HoleImagery? = if (holeRef == 2) gate.await() else null
        },
    )

    @Test
    fun theHoleOnShowStaysUntilThePictureOfTheNextOneHasArrived() = runTest(dispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<HoleImagery?>()
        val viewModel = viewModelWithSlowImagery(gate)
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(0)

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(0)
        assertThat(viewModel.uiState.value.changingHole).isTrue()

        gate.complete(null)
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        assertThat(viewModel.uiState.value.changingHole).isFalse()
    }

    @Test
    fun theArrowsStopAtTheFirstAndLastHole() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertThat(viewModel.uiState.value.canGoToPrevious).isFalse()

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        assertThat(viewModel.uiState.value.canGoToNext).isFalse()
        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(1)
        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.holeIndex).isEqualTo(0)
    }
}
