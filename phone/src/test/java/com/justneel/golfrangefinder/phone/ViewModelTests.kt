package com.justneel.golfrangefinder.phone

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.phone.bag.BagViewModel
import com.justneel.golfrangefinder.phone.courses.CoursesViewModel
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetailViewModel
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.course.CourseRepository
import com.justneel.golfrangefinder.phone.data.location.CurrentLocationProvider
import com.justneel.golfrangefinder.phone.nearby.LocationUnavailableException
import com.justneel.golfrangefinder.phone.nearby.NearbyViewModel
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import com.justneel.golfrangefinder.phone.round.session.RoundInProgressException
import com.justneel.golfrangefinder.phone.round.session.RoundSession
import com.justneel.golfrangefinder.phone.round.session.SessionState
import com.justneel.golfrangefinder.phone.sync.WatchSync
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTests {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val here = LatLng(37.98, -122.06)
    private val hole = Hole(1, listOf(here, LatLng(37.981, -122.06)), green = listOf(here, here, here))
    private val course = Course(5L, "Test Course", listOf(hole))

    @Test
    fun coursesListShowsSavedCourses() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.savedCourses() } returns listOf(course)

        val state = CoursesViewModel(repo, roundSession()).uiState.value

        assertThat(state.courses).isInstanceOf(Success::class.java)
        val item = state.courses()!!.single()
        assertThat(item.name).isEqualTo("Test Course")
        assertThat(item.isPlayable).isTrue()
    }

    @Test
    fun coursesListReportsAFailure() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.savedCourses() } throws IllegalStateException("disk error")

        assertThat(CoursesViewModel(repo, roundSession()).uiState.value.courses).isInstanceOf(Fail::class.java)
    }

    @Test
    fun nearbySearchFailsWithoutALocation() = runTest(dispatcher) {
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns null
        val viewModel = NearbyViewModel(mockk(), locationProvider)

        viewModel.search()

        val search = viewModel.uiState.value.search
        assertThat(search).isInstanceOf(Fail::class.java)
        assertThat((search as Fail).error).isInstanceOf(LocationUnavailableException::class.java)
    }

    @Test
    fun typingThreeLettersSearchesByNameAfterAShortPause() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val buchanan = CourseSummaryDto(5L, "Buchanan Fields", here, holeCount = 9, hasScorecard = true)
        coEvery { repo.search("buc") } returns listOf(buchanan)
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>())

        viewModel.onQueryChanged("bu")
        advanceTimeBy(1_000)
        io.mockk.coVerify(exactly = 0) { repo.search(any()) }

        viewModel.onQueryChanged("buc")
        io.mockk.coVerify(exactly = 0) { repo.search(any()) }
        advanceTimeBy(400)

        assertThat(viewModel.uiState.value.search()).containsExactly(buchanan)
    }

    @Test
    fun keepingOnTypingOnlySearchesForTheLastText() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.search(any()) } returns emptyList()
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>())

        viewModel.onQueryChanged("buc")
        advanceTimeBy(100)
        viewModel.onQueryChanged("buch")
        advanceTimeBy(1_000)

        io.mockk.coVerify(exactly = 1) { repo.search(any()) }
        io.mockk.coVerify { repo.search("buch") }
    }

    @Test
    fun clearingTheSearchBoxGoesBackToCoursesNearby() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val nearby = CourseSummaryDto(5L, "Close By", here, holeCount = 9, hasScorecard = false)
        coEvery { repo.findNearby(here) } returns listOf(nearby)
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns here
        val viewModel = NearbyViewModel(repo, locationProvider)

        viewModel.onQueryChanged("")

        assertThat(viewModel.uiState.value.search()).containsExactly(nearby)
    }

    @Test
    fun nearbyDownloadMarksTheCourseSaved() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val summary = CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true)
        coEvery { repo.findNearby(here) } returns listOf(summary)
        coEvery { repo.download(5L) } returns course
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns here
        val viewModel = NearbyViewModel(repo, locationProvider)

        viewModel.search()
        viewModel.download(summary)

        assertThat(viewModel.uiState.value.search()).containsExactly(summary)
        assertThat(viewModel.uiState.value.downloaded).containsExactly(5L)
        assertThat(viewModel.uiState.value.downloading).isEmpty()
    }

    @Test
    fun nearbyDownloadOfACourseWithNoMapDataSaysSoWithoutAskingTheServer() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val unmapped = CourseSummaryDto(7L, "Half Moon Bay Ocean", here, holeCount = 0, hasScorecard = true, mapped = false)
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>())

        viewModel.download(unmapped)

        assertThat(viewModel.uiState.value.courseNotMapped).isTrue()
        assertThat(viewModel.uiState.value.downloading).isEmpty()
        assertThat(viewModel.uiState.value.downloaded).isEmpty()
        io.mockk.coVerify(exactly = 0) { repo.download(any()) }
    }

    @Test
    fun nearbyDownloadReportsACourseTheServerSaysHasNoData() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val summary = CourseSummaryDto(7L, "Out of date", here, holeCount = 9, hasScorecard = false)
        coEvery { repo.download(7L) } throws com.justneel.golfrangefinder.shared.api.ApiException(
            404, "We don't have this course's data yet.", com.justneel.golfrangefinder.shared.api.ERROR_COURSE_NOT_MAPPED,
        )
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>())

        viewModel.download(summary)

        assertThat(viewModel.uiState.value.courseNotMapped).isTrue()
        assertThat(viewModel.uiState.value.downloadError).isNull()
    }

    @Test
    fun nearbyDownloadShowsAnErrorWhenEveryServerFails() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.download(5L) } throws RuntimeException("All Overpass endpoints failed")
        val viewModel = NearbyViewModel(repo, mockk())

        viewModel.download(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        assertThat(viewModel.uiState.value.downloadError).contains("Overpass")
        assertThat(viewModel.uiState.value.downloaded).isEmpty()
    }

    @Test
    fun bagListsEveryStandardClubAndSavesChanges() = runTest(dispatcher) {
        val bag = MutableStateFlow(ClubBag.Default)
        val saved = mutableListOf<ClubBag>()
        val repo = object : ClubBagRepository {
            override val bag = bag
            override suspend fun save(bag: ClubBag) { saved += bag; this.bag.value = bag }
        }
        val sync = mockk<WatchSync>(relaxed = true)
        val viewModel = BagViewModel(repo, sync)
        // The bag state only updates while something collects it.
        backgroundScope.launchCollect(viewModel)

        assertThat(viewModel.uiState.value.clubCount).isEqualTo(12)

        viewModel.setInBag("driver", false)
        assertThat(saved.last().find("driver")).isNull()
        // The driver is still listed, so it can be switched back on.
        assertThat(viewModel.uiState.value.items.any { it.club.id == "driver" && !it.inBag }).isTrue()

        viewModel.adjustCarry("7i", 5)
        assertThat(saved.last().find("7i")?.typicalCarryYards).isEqualTo(155)
        // Every change goes to the watch.
        coVerify(exactly = 2) { sync.sendBag(any()) }
    }

    private fun kotlinx.coroutines.CoroutineScope.launchCollect(viewModel: BagViewModel) =
        launch { viewModel.uiState.collect { } }

    private val threeHoleCourse = Course(5L, "Test Course", (1..3).map { Hole(it, listOf(here, LatLng(37.981, -122.06)), green = listOf(here, here, here)) })

    private fun courseDetailViewModel(
        session: RoundSession,
        course: Course = threeHoleCourse,
    ): CourseDetailViewModel {
        val repo = mockk<CourseRepository>()
        coEvery { repo.get(5L) } returns course
        return CourseDetailViewModel(androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("courseId" to 5L)), repo, session)
    }

    private fun roundSession(state: SessionState = SessionState()): RoundSession {
        val session = mockk<RoundSession>(relaxed = true)
        every { session.state } returns MutableStateFlow(state)
        return session
    }

    @Test
    fun courseDetailStartsARoundOnTheChosenHole() = runTest(dispatcher) {
        val session = roundSession()
        val viewModel = courseDetailViewModel(session)

        viewModel.onStartingHoleChanged(1)
        viewModel.startRound()

        coVerify { session.start(5L, 2) }
        assertThat(viewModel.uiState.value.startRound).isInstanceOf(Success::class.java)
    }

    @Test
    fun courseDetailStartsFromTheChosenTee() = runTest(dispatcher) {
        val tees = listOf(
            com.justneel.golfrangefinder.shared.scorecard.Tee("blue", "Blue", totalYards = 6000, par = 9),
            com.justneel.golfrangefinder.shared.scorecard.Tee("red", "Red", totalYards = 5000, gender = "w", par = 8),
        )
        val holes = (1..3).map {
            com.justneel.golfrangefinder.shared.scorecard.HoleCard(
                it, par = if (it == 1) 4 else 3, parByTee = if (it == 1) mapOf("red" to 3) else emptyMap(),
                yards = mapOf("blue" to 100, "red" to 90),
            )
        }
        val card = com.justneel.golfrangefinder.shared.scorecard.Scorecard(5L, tees, holes)
        val session = roundSession()
        val viewModel = courseDetailViewModel(session, threeHoleCourse.withScorecard(card))

        // The first tee that isn't the women's set is chosen to begin with.
        assertThat(viewModel.uiState.value.teeId).isEqualTo("blue")
        assertThat(viewModel.uiState.value.detail()!!.tees.map { it.par }).containsExactly(9, 8).inOrder()

        viewModel.onTeeSelected("red")
        viewModel.startRound()

        coVerify { session.start(5L, 1, "red") }
    }

    @Test
    fun theStartingHoleWrapsAroundTheCourse() = runTest(dispatcher) {
        val viewModel = courseDetailViewModel(roundSession())

        viewModel.onStartingHoleChanged(-1)
        assertThat(viewModel.uiState.value.startingHole).isEqualTo(3)

        viewModel.onStartingHoleChanged(1)
        assertThat(viewModel.uiState.value.startingHole).isEqualTo(1)
    }

    @Test
    fun courseDetailReportsWhenARoundIsAlreadyInProgress() = runTest(dispatcher) {
        val session = roundSession()
        coEvery { session.start(any(), any()) } throws RoundInProgressException()
        val viewModel = courseDetailViewModel(session)

        viewModel.startRound()

        val result = viewModel.uiState.value.startRound
        assertThat(result).isInstanceOf(Fail::class.java)
        assertThat((result as Fail).error).isInstanceOf(RoundInProgressException::class.java)
    }

    @Test
    fun courseDetailForgetsTheStartOnceTheScreenMovedOn() = runTest(dispatcher) {
        val viewModel = courseDetailViewModel(roundSession())
        viewModel.startRound()
        assertThat(viewModel.uiState.value.startRound).isInstanceOf(Success::class.java)

        viewModel.onRoundStartHandled()

        assertThat(viewModel.uiState.value.startRound).isEqualTo(Uninitialized)
    }

    @Test
    fun coursesListOffersTheWayBackIntoARoundInProgress() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.savedCourses() } returns listOf(course)
        val round = com.justneel.golfrangefinder.shared.round.RoundEngine.start(course, 1, "r1", 0L)

        val state = CoursesViewModel(repo, roundSession(SessionState(round = round))).uiState.value

        assertThat(state.activeRound).isEqualTo(com.justneel.golfrangefinder.phone.courses.ActiveRound("Test Course", 1))
    }

    @Test
    fun roundDetailNamesClubsAndKeepsDistances() = runTest(dispatcher) {
        val round = com.justneel.golfrangefinder.shared.round.Round(
            id = "r1", courseId = 5L, courseName = "Test Course", startedAtMs = 0L,
            holes = listOf(
                com.justneel.golfrangefinder.shared.round.HoleScore(
                    holeRef = 1,
                    shots = listOf(
                        com.justneel.golfrangefinder.shared.round.Shot(1, 1, "driver", com.justneel.golfrangefinder.shared.round.ShotRating.Good, here, 0L, 240),
                        // A club that was later removed from the bag still gets its name.
                        com.justneel.golfrangefinder.shared.round.Shot(1, 2, "7i", com.justneel.golfrangefinder.shared.round.ShotRating.Bad, here, 0L, null),
                    ),
                    putts = 2,
                ),
            ),
        )
        val roundRepo = mockk<com.justneel.golfrangefinder.phone.data.round.RoundRepository>()
        coEvery { roundRepo.get("r1") } returns round
        val bagRepo = object : ClubBagRepository {
            override val bag = MutableStateFlow(ClubBag(ClubBag.Default.clubs.filter { it.id == "driver" }))
            override suspend fun save(bag: ClubBag) = Unit
        }

        val viewModel = com.justneel.golfrangefinder.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, bagRepo,
        )

        val detail = viewModel.uiState.value.detail()!!
        assertThat(detail.totalStrokes).isEqualTo(4)
        assertThat(detail.holes.single().shots.map { it.clubName }).containsExactly("Driver", "7 Iron").inOrder()
        assertThat(detail.holes.single().shots[0].distanceYards).isEqualTo(240)
        assertThat(detail.holes.single().shots[1].distanceYards).isNull()
    }
}
