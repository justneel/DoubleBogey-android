package com.maphack.doublebogey.phone

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.bag.BagViewModel
import com.maphack.doublebogey.phone.coursedetail.CourseDetailViewModel
import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.course.CourseRepository
import com.maphack.doublebogey.phone.data.location.CurrentLocationProvider
import com.maphack.doublebogey.phone.data.network.NetworkMonitor
import com.maphack.doublebogey.phone.nearby.LocationUnavailableException
import com.maphack.doublebogey.phone.nearby.NearbyViewModel
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.api.CourseSummaryDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import com.maphack.doublebogey.phone.round.session.CourseRoundStarter
import com.maphack.doublebogey.phone.round.session.RoundInProgressException
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.round.session.SessionState
import com.maphack.doublebogey.phone.sync.WatchSync
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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

    private val starter = mockk<CourseRoundStarter>(relaxed = true)
    private val here = LatLng(37.98, -122.06)
    private val hole = Hole(1, listOf(here, LatLng(37.981, -122.06)), green = listOf(here, here, here))
    private val course = Course(5L, "Test Course", listOf(hole))

    @Test
    fun nearbySearchFailsWithoutALocation() = runTest(dispatcher) {
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns null
        val viewModel = NearbyViewModel(mockk(), locationProvider, starter, onlineNetwork)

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
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>(), starter, onlineNetwork)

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
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>(), starter, onlineNetwork)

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
        val viewModel = NearbyViewModel(repo, locationProvider, starter, onlineNetwork)

        viewModel.onQueryChanged("")

        assertThat(viewModel.uiState.value.search()).containsExactly(nearby)
    }

    private val onlineNetwork = object : NetworkMonitor {
        override val online = kotlinx.coroutines.flow.flowOf(true)
    }

    @Test
    fun aFailedSearchRetriesAfterAPause() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val nearby = CourseSummaryDto(5L, "Buchanan Fields", here, holeCount = 9, hasScorecard = true)
        var calls = 0
        coEvery { repo.findNearby(here) } answers { if (calls++ == 0) throw java.io.IOException("offline") else listOf(nearby) }
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns here
        val viewModel = NearbyViewModel(repo, locationProvider, starter, onlineNetwork)

        viewModel.search()
        assertThat(viewModel.uiState.value.search).isInstanceOf(Fail::class.java)
        advanceTimeBy(3_500)

        assertThat(viewModel.uiState.value.search()).containsExactly(nearby)
    }

    @Test
    fun aFailedSearchRetriesAtOnceWhenTheNetworkComesBack() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        val nearby = CourseSummaryDto(5L, "Buchanan Fields", here, holeCount = 9, hasScorecard = true)
        var calls = 0
        coEvery { repo.findNearby(here) } answers { if (calls++ == 0) throw java.io.IOException("offline") else listOf(nearby) }
        val locationProvider = mockk<CurrentLocationProvider>()
        coEvery { locationProvider.currentPosition() } returns here
        val network = kotlinx.coroutines.flow.MutableStateFlow(true)
        val monitor = object : NetworkMonitor { override val online = network }
        val viewModel = NearbyViewModel(repo, locationProvider, starter, monitor)

        network.value = false
        viewModel.search()
        assertThat(viewModel.uiState.value.search).isInstanceOf(Fail::class.java)
        assertThat(viewModel.uiState.value.online).isFalse()
        network.value = true

        assertThat(viewModel.uiState.value.search()).containsExactly(nearby)
    }

    @Test
    fun aRefusedTokenIsNotRetried() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>()
        coEvery { repo.search(any()) } throws com.maphack.doublebogey.shared.api.ApiException(401, "no")
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onQueryChanged("buc")
        advanceTimeBy(60_000)

        io.mockk.coVerify(exactly = 1) { repo.search(any()) }
    }

    @Test
    fun aCourseWithSeveralTeesAsksWhichToPlayFromAndStartsFromTheChosenOne() = runTest(dispatcher) {
        val tees = listOf(com.maphack.doublebogey.shared.scorecard.Tee("white", "White"), com.maphack.doublebogey.shared.scorecard.Tee("blue", "Blue"))
        coEvery { starter.tees(5L) } returns tees
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        assertThat(viewModel.uiState.value.teeChoice?.tees).isEqualTo(tees)
        assertThat(viewModel.uiState.value.roundStarted).isFalse()
        coVerify(exactly = 0) { starter.start(any(), any()) }

        viewModel.onTeeSelected("blue")

        coVerify { starter.start(5L, "blue") }
        assertThat(viewModel.uiState.value.roundStarted).isTrue()
        assertThat(viewModel.uiState.value.teeChoice).isNull()
    }

    @Test
    fun aCourseWithOneTeeOrNoneStartsWithoutAsking() = runTest(dispatcher) {
        coEvery { starter.tees(5L) } returns listOf(com.maphack.doublebogey.shared.scorecard.Tee("white", "White"))
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        assertThat(viewModel.uiState.value.teeChoice).isNull()
        assertThat(viewModel.uiState.value.roundStarted).isTrue()
    }

    @Test
    fun closingTheTeeChoiceStartsNothing() = runTest(dispatcher) {
        coEvery { starter.tees(5L) } returns listOf(com.maphack.doublebogey.shared.scorecard.Tee("white", "White"), com.maphack.doublebogey.shared.scorecard.Tee("blue", "Blue"))
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)
        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        viewModel.onTeeChoiceDismissed()

        assertThat(viewModel.uiState.value.teeChoice).isNull()
        assertThat(viewModel.uiState.value.roundStarted).isFalse()
    }

    @Test
    fun selectingANearbyCourseStartsARound() = runTest(dispatcher) {
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        coVerify { starter.start(5L) }
        assertThat(viewModel.uiState.value.roundStarted).isTrue()
        assertThat(viewModel.uiState.value.starting).isNull()
    }

    @Test
    fun theScreenForgetsTheStartOnceItMovedOn() = runTest(dispatcher) {
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)
        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        viewModel.onRoundStartHandled()

        assertThat(viewModel.uiState.value.roundStarted).isFalse()
    }

    @Test
    fun selectingACourseWithNoMapDataSaysSoWithoutStartingAnything() = runTest(dispatcher) {
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(7L, "Half Moon Bay Ocean", here, holeCount = 0, hasScorecard = true, mapped = false))

        assertThat(viewModel.uiState.value.courseNotMapped).isTrue()
        assertThat(viewModel.uiState.value.starting).isNull()
        coVerify(exactly = 0) { starter.start(any()) }
    }

    @Test
    fun selectingACourseTheServerSaysHasNoDataSaysSo() = runTest(dispatcher) {
        coEvery { starter.start(7L) } throws com.maphack.doublebogey.shared.api.ApiException(
            404, "We don't have this course's data yet.", com.maphack.doublebogey.shared.api.ERROR_COURSE_NOT_MAPPED,
        )
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(7L, "Out of date", here, holeCount = 9, hasScorecard = false))

        assertThat(viewModel.uiState.value.courseNotMapped).isTrue()
        assertThat(viewModel.uiState.value.downloadError).isNull()
        assertThat(viewModel.uiState.value.roundStarted).isFalse()
    }

    @Test
    fun anAppTheServerTurnsAwayAsksForAnUpdate() = runTest(dispatcher) {
        val tooOld = com.maphack.doublebogey.shared.api.ApiException(
            426, "Update Double Bogey.", com.maphack.doublebogey.shared.api.ERROR_UPDATE_REQUIRED,
        )
        val repo = mockk<CourseRepository>()
        coEvery { repo.search(any()) } throws tooOld
        coEvery { starter.start(7L) } throws tooOld
        val viewModel = NearbyViewModel(repo, mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onQueryChanged("buc")
        advanceTimeBy(60_000)
        assertThat(viewModel.uiState.value.updateRequired).isTrue()
        io.mockk.coVerify(exactly = 1) { repo.search(any()) }

        viewModel.onCourseSelected(CourseSummaryDto(7L, "Out of date", here, holeCount = 9, hasScorecard = false))
        assertThat(viewModel.uiState.value.updateRequired).isTrue()
        assertThat(viewModel.uiState.value.downloadError).isNull()
    }

    @Test
    fun aFailureStartingTheRoundIsShown() = runTest(dispatcher) {
        coEvery { starter.start(5L) } throws RuntimeException("All Overpass endpoints failed")
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        assertThat(viewModel.uiState.value.downloadError).contains("Overpass")
        assertThat(viewModel.uiState.value.roundStarted).isFalse()
    }

    @Test
    fun startingWhileARoundIsUnderwayIsReportedAsThat() = runTest(dispatcher) {
        coEvery { starter.start(5L) } throws RoundInProgressException()
        val viewModel = NearbyViewModel(mockk(), mockk<CurrentLocationProvider>(), starter, onlineNetwork)

        viewModel.onCourseSelected(CourseSummaryDto(5L, "Test Course", here, holeCount = 9, hasScorecard = true))

        assertThat(viewModel.uiState.value.roundInProgress).isTrue()
        assertThat(viewModel.uiState.value.downloadError).isNull()
    }

    @Test
    fun theStarterDownloadsACourseThePhoneDoesntHaveThenStartsFromTheFirstHole() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>(relaxed = true)
        coEvery { repo.get(5L) } returns null
        coEvery { repo.download(5L) } returns course
        val session = mockk<RoundSession>(relaxed = true)

        CourseRoundStarter(repo, session, roundHistory()).start(5L)

        coVerify { repo.download(5L) }
        coVerify { session.start(5L, 1, null) }
    }

    @Test
    fun theStarterSkipsTheDownloadForASavedCourse() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>(relaxed = true)
        coEvery { repo.get(5L) } returns course
        val session = mockk<RoundSession>(relaxed = true)

        CourseRoundStarter(repo, session, roundHistory()).start(5L)

        coVerify(exactly = 0) { repo.download(any()) }
        coVerify { session.start(5L, 1, null) }
    }

    private fun roundHistory(vararg playedCourseIds: Long): com.maphack.doublebogey.phone.data.round.RoundRepository {
        // The first id was played most recently.
        val rounds = playedCourseIds.mapIndexed { index, id ->
            com.maphack.doublebogey.shared.round.Round("r$index", id, "Course $id", startedAtMs = 10_000L - index, holes = emptyList())
        }
        val repo = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { repo.all() } returns rounds.reversed()
        return repo
    }

    private fun savedCourses(vararg ids: Long) = ids.map { Course(it, "Course $it", listOf(hole)) }

    @Test
    fun thePhoneKeepsTheThreeCoursesPlayedMostRecently() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>(relaxed = true)
        coEvery { repo.get(5L) } returns course
        coEvery { repo.savedCourses() } returns savedCourses(5L, 1L, 2L, 3L, 4L)

        // Played most recently first: 5 (now), then 1, 2, 3, 4.
        CourseRoundStarter(repo, mockk(relaxed = true), roundHistory(1L, 2L, 3L, 4L)).start(5L)

        coVerify(exactly = 0) { repo.delete(5L) }
        coVerify(exactly = 0) { repo.delete(1L) }
        coVerify(exactly = 0) { repo.delete(2L) }
        coVerify { repo.delete(3L) }
        coVerify { repo.delete(4L) }
    }

    @Test
    fun aCourseThatWasPlayedBeforeAndIsPlayedAgainDoesNotTakeTwoSlots() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>(relaxed = true)
        coEvery { repo.get(5L) } returns course
        coEvery { repo.savedCourses() } returns savedCourses(5L, 1L, 2L, 3L)

        CourseRoundStarter(repo, mockk(relaxed = true), roundHistory(5L, 1L, 5L, 2L, 3L)).start(5L)

        // 5, then 1, then 2 are kept. 3 goes.
        coVerify { repo.delete(3L) }
        coVerify(exactly = 0) { repo.delete(2L) }
        coVerify(exactly = 0) { repo.delete(1L) }
    }

    @Test
    fun aFailureCleaningUpDoesNotFailTheRound() = runTest(dispatcher) {
        val repo = mockk<CourseRepository>(relaxed = true)
        coEvery { repo.get(5L) } returns course
        coEvery { repo.savedCourses() } throws RuntimeException("disk error")
        val session = mockk<RoundSession>(relaxed = true)

        CourseRoundStarter(repo, session, roundHistory()).start(5L)

        coVerify { session.start(5L, 1, null) }
    }

    @Test
    fun turningOffTheWatchIsSavedAndSentToTheWatchSettings() = runTest(dispatcher) {
        val settings = FakeAppSettings()
        val sync = mockk<WatchSync>(relaxed = true)
        val viewModel = settingsViewModel(settings, sync)

        viewModel.onWatchEnabledChanged(false)

        assertThat(settings.value.watchEnabled).isFalse()
        assertThat(viewModel.uiState.value.watchEnabled).isFalse()
        coVerify { sync.sendSettings(settings.value.forWatch) }
    }

    @Test
    fun turningOffHitRatingIsSavedAndSentToTheWatch() = runTest(dispatcher) {
        val settings = FakeAppSettings()
        val sync = mockk<WatchSync>(relaxed = true)
        val viewModel = settingsViewModel(settings, sync)

        viewModel.onRateHitsChanged(false)

        assertThat(viewModel.uiState.value.rateHits).isFalse()
        coVerify { sync.sendSettings(com.maphack.doublebogey.shared.settings.WatchSettings(rateHits = false)) }
    }

    private class FakeAppSettings : com.maphack.doublebogey.phone.data.settings.AppSettingsRepository {
        val flow = MutableStateFlow(com.maphack.doublebogey.phone.data.settings.AppSettings())
        val value get() = flow.value
        override val settings = flow
        override suspend fun save(settings: com.maphack.doublebogey.phone.data.settings.AppSettings) { flow.value = settings }
    }

    private fun settingsViewModel(settings: FakeAppSettings, sync: WatchSync): com.maphack.doublebogey.phone.settings.SettingsViewModel {
        return com.maphack.doublebogey.phone.settings.SettingsViewModel(
            settings, sync, mockk<com.maphack.doublebogey.phone.data.health.ExerciseWriter>(relaxed = true),
            object : com.maphack.doublebogey.phone.data.flags.FlagConfigRepository {
                override val config = flowOf(com.maphack.doublebogey.shared.flags.FlagConfig(installId = "install-1"))
                override suspend fun refresh() = Unit
            },
        )
    }

    @Test
    fun settingsShowThisInstallsId() = runTest(dispatcher) {
        val viewModel = settingsViewModel(FakeAppSettings(), mockk(relaxed = true))
        assertThat(viewModel.uiState.value.installId).isEqualTo("install-1")
    }

    @Test
    fun homeEndsTheRoundAndShowsItsSummary() = runTest(dispatcher) {
        val rounds = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { rounds.all() } returns emptyList()
        val connection = object : com.maphack.doublebogey.phone.sync.WatchConnection {
            override fun connected() = MutableStateFlow(false)
        }
        val sessionState = MutableStateFlow(SessionState())
        val session = mockk<RoundSession>(relaxed = true)
        every { session.state } returns sessionState
        val viewModel = com.maphack.doublebogey.phone.home.HomeViewModel(session, rounds, connection, FakeAppSettings())

        viewModel.endRound()
        io.mockk.verify { session.endRound() }

        sessionState.value = SessionState(finishedRoundId = "r1")
        assertThat(viewModel.uiState.value.finishedRoundId).isEqualTo("r1")
        viewModel.onFinishedHandled()
        io.mockk.verify { session.acknowledgeFinished() }
    }

    @Test
    fun homeDiscardsTheRoundAndForgetsItWasDiscarded() = runTest(dispatcher) {
        val rounds = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { rounds.all() } returns emptyList()
        val connection = object : com.maphack.doublebogey.phone.sync.WatchConnection {
            override fun connected() = MutableStateFlow(false)
        }
        val sessionState = MutableStateFlow(SessionState())
        val session = mockk<RoundSession>(relaxed = true)
        every { session.state } returns sessionState
        val viewModel = com.maphack.doublebogey.phone.home.HomeViewModel(session, rounds, connection, FakeAppSettings())

        viewModel.discardRound()
        io.mockk.verify { session.discardRound() }

        sessionState.value = SessionState(roundDiscarded = true)
        assertThat(viewModel.uiState.value.roundDiscarded).isTrue()
    }

    @Test
    fun homeLeavesOutRoundsWithNoHolesFromTheStats() = runTest(dispatcher) {
        val empty = com.maphack.doublebogey.shared.round.Round("e", 5L, "Test Course", 2_000L, holes = emptyList())
        val rounds = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { rounds.all() } returns listOf(empty)
        val connection = object : com.maphack.doublebogey.phone.sync.WatchConnection {
            override fun connected() = MutableStateFlow(false)
        }
        val viewModel = com.maphack.doublebogey.phone.home.HomeViewModel(roundSession(), rounds, connection, FakeAppSettings())

        assertThat(viewModel.uiState.value.recentRounds).isEmpty()
        assertThat(viewModel.uiState.value.stats).isNull()
    }

    @Test
    fun homeShowsTheHandicapOnceThreeRoundsCountAndFollowsTheCap() = runTest(dispatcher) {
        fun played(id: String, at: Long, blowUp: Int) = com.maphack.doublebogey.shared.round.Round(
            id, 5L, "Test Course", at,
            holes = (1..18).map { com.maphack.doublebogey.shared.round.HoleScore(it, shots = emptyList(), putts = if (it == 1) blowUp else 5, par = 5) },
            teeRating = 70.0, teeSlope = 113,
        )
        val rounds = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { rounds.all() } returns listOf(played("a", 3L, 15), played("b", 2L, 10), played("c", 1L, 10))
        val connection = object : com.maphack.doublebogey.phone.sync.WatchConnection {
            override fun connected() = MutableStateFlow(false)
        }
        val settings = FakeAppSettings()
        val viewModel = com.maphack.doublebogey.phone.home.HomeViewModel(roundSession(), rounds, connection, settings)

        // At par + 2 every round counts as 92 (differential 22), whatever the blow-up hole cost. The index is the best, less 2.
        val handicap = viewModel.uiState.value.handicap!!
        assertThat(handicap.countingRounds).isEqualTo(3)
        assertThat(handicap.index!!.value).isEqualTo(20.0)

        settings.save(settings.value.copy(maxScoreOverPar = 6))
        assertThat(viewModel.uiState.value.handicap!!.index!!.value).isEqualTo(23.0)
    }

    @Test
    fun theScorecardDiscardsTheRound() = runTest(dispatcher) {
        val session = mockk<RoundSession>(relaxed = true)
        every { session.state } returns MutableStateFlow(SessionState())
        val viewModel = com.maphack.doublebogey.phone.scorecard.ScorecardViewModel(session)

        viewModel.onDiscardRound()

        io.mockk.verify { session.discardRound() }
    }

    @Test
    fun homeShowsTheRoundInProgress() = runTest(dispatcher) {
        val round = com.maphack.doublebogey.shared.round.RoundEngine.start(course, 1, "r1", 0L)
        val rounds = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { rounds.all() } returns emptyList()
        val connection = object : com.maphack.doublebogey.phone.sync.WatchConnection {
            override fun connected() = MutableStateFlow(false)
        }
        val viewModel = com.maphack.doublebogey.phone.home.HomeViewModel(roundSession(SessionState(round = round)), rounds, connection, FakeAppSettings())

        assertThat(viewModel.uiState.value.liveRound?.holeRef).isEqualTo(1)
        assertThat(viewModel.uiState.value.liveRound?.holesDone).isEqualTo(0)
    }

    private class FakeBag(initial: ClubBag = ClubBag.Default) : ClubBagRepository {
        val flow = MutableStateFlow(initial)
        val saved = mutableListOf<ClubBag>()
        override val bag = flow
        override suspend fun save(bag: ClubBag) { saved += bag; flow.value = bag }
    }

    private fun noRounds() = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>().also { coEvery { it.all() } returns emptyList() }

    @Test
    fun bagAddsAClubFromAGroupInBagOrder() = runTest(dispatcher) {
        val repo = FakeBag()
        val sync = mockk<WatchSync>(relaxed = true)
        val viewModel = BagViewModel(com.maphack.doublebogey.phone.bag.BagEditor(repo, sync), repo, noRounds())
        // The bag state only updates while something collects it.
        backgroundScope.launchCollect(viewModel)

        assertThat(viewModel.uiState.value.clubCount).isEqualTo(12)
        assertThat(viewModel.uiState.value.picker).isNull()

        viewModel.onAddClicked()
        assertThat(viewModel.uiState.value.picker?.category).isNull()
        // Every group still has clubs to add, and the putter is one of them.
        assertThat(viewModel.uiState.value.picker?.categories?.map { it.available }).containsExactly(4, 5, 3, 1).inOrder()

        viewModel.onCategoryChosen(com.maphack.doublebogey.shared.club.ClubCategory.Woods)
        // The driver, 3 wood, and 5 wood are already in the bag.
        assertThat(viewModel.uiState.value.picker?.clubs?.map { it.id }).containsExactly("2w", "4w", "7w", "9w").inOrder()

        viewModel.onClubChosen("4w")

        assertThat(viewModel.uiState.value.picker).isNull()
        assertThat(repo.saved.last().clubs.map { it.id }.take(4)).containsExactly("driver", "3w", "4w", "5w").inOrder()
        coVerify(exactly = 1) { sync.sendBag(any()) }
    }

    @Test
    fun choosingThePutterAddsItAtOnce() = runTest(dispatcher) {
        val repo = FakeBag()
        val viewModel = BagViewModel(com.maphack.doublebogey.phone.bag.BagEditor(repo, mockk(relaxed = true)), repo, noRounds())
        backgroundScope.launchCollect(viewModel)

        viewModel.onAddClicked()
        viewModel.onCategoryChosen(com.maphack.doublebogey.shared.club.ClubCategory.Putter)

        assertThat(repo.saved.last().clubs.last().id).isEqualTo("putter")
        assertThat(viewModel.uiState.value.picker).isNull()
    }

    @Test
    fun backInTheAddSheetGoesUpOneLevelThenCloses() = runTest(dispatcher) {
        val repo = FakeBag()
        val viewModel = BagViewModel(com.maphack.doublebogey.phone.bag.BagEditor(repo, mockk(relaxed = true)), repo, noRounds())
        backgroundScope.launchCollect(viewModel)

        viewModel.onAddClicked()
        viewModel.onCategoryChosen(com.maphack.doublebogey.shared.club.ClubCategory.Irons)
        viewModel.onPickerBack()
        assertThat(viewModel.uiState.value.picker?.category).isNull()
        viewModel.onPickerBack()
        assertThat(viewModel.uiState.value.picker).isNull()
    }

    @Test
    fun clubDetailAdjustsTheCarryAndDeletesTheClub() = runTest(dispatcher) {
        val repo = FakeBag()
        val sync = mockk<WatchSync>(relaxed = true)
        val viewModel = com.maphack.doublebogey.phone.bag.ClubDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf("clubId" to "7i")),
            com.maphack.doublebogey.phone.bag.BagEditor(repo, sync), repo, FakeAppSettings(), noRounds(),
        )
        backgroundScope.launch { viewModel.uiState.collect { } }

        assertThat(viewModel.uiState.value.club?.id).isEqualTo("7i")
        assertThat(viewModel.uiState.value.closed).isFalse()

        viewModel.adjustCarry(5)
        assertThat(repo.saved.last().find("7i")?.typicalCarryYards).isEqualTo(155)

        viewModel.delete()
        assertThat(repo.saved.last().find("7i")).isNull()
        assertThat(viewModel.uiState.value.closed).isTrue()
        // Each change goes to the watch.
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
            com.maphack.doublebogey.shared.scorecard.Tee("blue", "Blue", totalYards = 6000, par = 9),
            com.maphack.doublebogey.shared.scorecard.Tee("red", "Red", totalYards = 5000, gender = "w", par = 8),
        )
        val holes = (1..3).map {
            com.maphack.doublebogey.shared.scorecard.HoleCard(
                it, par = if (it == 1) 4 else 3, parByTee = if (it == 1) mapOf("red" to 3) else emptyMap(),
                yards = mapOf("blue" to 100, "red" to 90),
            )
        }
        val card = com.maphack.doublebogey.shared.scorecard.Scorecard(5L, tees, holes)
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
    fun roundDetailListsTheHolesWithTheirStrokesAndPar() = runTest(dispatcher) {
        val round = com.maphack.doublebogey.shared.round.Round(
            id = "r1", courseId = 5L, courseName = "Test Course", startedAtMs = 0L,
            holes = listOf(
                com.maphack.doublebogey.shared.round.HoleScore(
                    holeRef = 1,
                    shots = listOf(
                        com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", com.maphack.doublebogey.shared.round.ShotRating.Good, here, 0L, 240),
                        com.maphack.doublebogey.shared.round.Shot(1, 2, "7i", com.maphack.doublebogey.shared.round.ShotRating.Bad, here, 0L, null),
                    ),
                    putts = 2, par = 4,
                ),
                com.maphack.doublebogey.shared.round.HoleScore(holeRef = 2, shots = emptyList(), putts = 3),
            ),
        )
        val roundRepo = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { roundRepo.get("r1") } returns round

        val viewModel = com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, mockk(relaxed = true), FakeAppSettings(),
        )

        val detail = viewModel.uiState.value.detail()!!
        assertThat(detail.totalStrokes).isEqualTo(7)
        assertThat(detail.holes.map { it.holeRef }).containsExactly(1, 2).inOrder()
        assertThat(detail.holes.map { it.strokes }).containsExactly(4, 3).inOrder()
        assertThat(detail.holes.map { it.par }).containsExactly(4, null).inOrder()
    }

    @Test
    fun roundDetailShowsWhatTheRoundCountsAsWithTheCap() = runTest(dispatcher) {
        val round = com.maphack.doublebogey.shared.round.Round(
            id = "r1", courseId = 5L, courseName = "Test Course", startedAtMs = 0L,
            holes = (1..18).map { com.maphack.doublebogey.shared.round.HoleScore(it, shots = emptyList(), putts = if (it == 1) 12 else 5, par = 5) },
            teeRating = 70.0, teeSlope = 113,
        )
        val roundRepo = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>()
        coEvery { roundRepo.get("r1") } returns round
        val settings = FakeAppSettings()

        val detail = com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, mockk(relaxed = true), settings,
        ).uiState.value.detail()!!

        // The 12 on the first hole is kept as entered, and counts as par 5 + 2 = 7.
        assertThat(detail.totalStrokes).isEqualTo(97)
        assertThat(detail.adjustedStrokes).isEqualTo(92)
        assertThat(detail.maxOverPar).isEqualTo(2)
        assertThat(detail.holes.first().strokes).isEqualTo(12)
        assertThat(detail.holes.first().cappedStrokes).isEqualTo(7)
        assertThat(detail.holes[1].cappedStrokes).isNull()
        assertThat(detail.differential).isEqualTo(22.0)

        settings.save(settings.value.copy(maxScoreOverPar = 4))
        val looser = com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, mockk(relaxed = true), settings,
        ).uiState.value.detail()!!
        assertThat(looser.adjustedStrokes).isEqualTo(94)
        assertThat(looser.differential).isEqualTo(24.0)
    }

    @Test
    fun theHighestScorePerHoleStepsWithinItsRange() = runTest(dispatcher) {
        val settings = FakeAppSettings()
        val viewModel = settingsViewModel(settings, mockk(relaxed = true))
        assertThat(settings.value.maxScoreOverPar).isEqualTo(2)

        viewModel.onMaxScoreOverParStep(1)
        assertThat(settings.value.maxScoreOverPar).isEqualTo(3)
        repeat(10) { viewModel.onMaxScoreOverParStep(1) }
        assertThat(settings.value.maxScoreOverPar).isEqualTo(com.maphack.doublebogey.shared.handicap.Handicap.MAX_MAX_OVER_PAR)
        repeat(10) { viewModel.onMaxScoreOverParStep(-1) }
        assertThat(settings.value.maxScoreOverPar).isEqualTo(com.maphack.doublebogey.shared.handicap.Handicap.MIN_MAX_OVER_PAR)
    }

    @Test
    fun deletingARoundRemovesItAndWhatTheWatchMeasured() = runTest(dispatcher) {
        val roundRepo = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>(relaxed = true)
        val exercise = mockk<com.maphack.doublebogey.phone.data.health.ExerciseResults>(relaxed = true)
        coEvery { roundRepo.get("r1") } returns com.maphack.doublebogey.shared.round.Round("r1", 5L, "Test Course", startedAtMs = 0L, holes = emptyList())
        val viewModel = com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, exercise, FakeAppSettings(),
        )

        viewModel.delete()

        coVerify { roundRepo.delete("r1") }
        coVerify { exercise.delete("r1") }
        assertThat(viewModel.uiState.value.deleted).isTrue()
    }

    @Test
    fun aRoundThatCouldNotBeDeletedStaysOnScreen() = runTest(dispatcher) {
        val roundRepo = mockk<com.maphack.doublebogey.phone.data.round.RoundRepository>(relaxed = true)
        coEvery { roundRepo.get("r1") } returns com.maphack.doublebogey.shared.round.Round("r1", 5L, "Test Course", startedAtMs = 0L, holes = emptyList())
        coEvery { roundRepo.delete("r1") } throws java.io.IOException("disk full")
        val viewModel = com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel(
            androidx.lifecycle.SavedStateHandle(mapOf<String, Any>("roundId" to "r1")), roundRepo, mockk(relaxed = true), FakeAppSettings(),
        )

        viewModel.delete()

        assertThat(viewModel.uiState.value.deleted).isFalse()
    }
}
