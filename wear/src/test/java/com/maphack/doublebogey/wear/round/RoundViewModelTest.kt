package com.maphack.doublebogey.wear.round

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.imagery.ImageBounds
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.Device
import com.maphack.doublebogey.shared.round.RoundMerge
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.ShotRating
import com.maphack.doublebogey.wear.data.swing.SwingEvent
import com.maphack.doublebogey.wear.Routes
import com.maphack.doublebogey.wear.data.bag.ClubBagRepository
import com.maphack.doublebogey.wear.data.course.CourseRepository
import com.maphack.doublebogey.wear.data.course.CourseSummary
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.wear.data.heading.HeadingSource
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import com.maphack.doublebogey.wear.data.imagery.ImageryRepository
import com.maphack.doublebogey.wear.data.location.LocationSource
import com.maphack.doublebogey.wear.data.location.PlayerLocation
import com.maphack.doublebogey.wear.data.round.InProgressRoundStore
import com.maphack.doublebogey.shared.round.ClubDistances
import com.maphack.doublebogey.wear.data.club.ClubDistancesRepository
import com.maphack.doublebogey.wear.data.weather.InMemoryWindRepository
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.shared.weather.WindKind
import com.maphack.doublebogey.wear.data.round.RoundRepository
import com.maphack.doublebogey.wear.round.session.RoundSession
import com.maphack.doublebogey.wear.sync.PhoneSync
import com.maphack.doublebogey.shared.exercise.ExerciseSummary
import com.maphack.doublebogey.wear.data.exercise.ExerciseRecorder
import kotlinx.coroutines.flow.flowOf
import com.maphack.doublebogey.shared.round.RoundSnapshot
import kotlinx.coroutines.CoroutineScope
import com.maphack.doublebogey.wear.data.sim.SimulationController
import com.maphack.doublebogey.wear.data.sim.SimulationMode
import com.maphack.doublebogey.wear.data.swing.SwingSource
import com.maphack.doublebogey.wear.haptics.Haptics
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoundViewModelTest {
    private val tee = LatLng(37.98, -122.06)
    private fun north(p: LatLng, meters: Double) = LatLng(p.lat + meters / 111_195.0, p.lon)

    private var slopingFirstHole = false
    private val hole1 get() = Hole(
        ref = 1,
        line = listOf(tee, north(tee, 300.0)),
        elevation = if (slopingFirstHole) com.maphack.doublebogey.shared.model.HoleElevation(listOf(50.0, 70.0), resolutionMeters = 1) else null,
        green = north(tee, 300.0).let { g ->
            listOf(
                g.copy(lon = g.lon - 0.0001), g.copy(lon = g.lon + 0.0001),
                north(g, 15.0).copy(lon = g.lon + 0.0001), north(g, 15.0).copy(lon = g.lon - 0.0001),
            )
        },
    )
    private val hole2 get() = hole1.copy(ref = 2, line = hole1.line.map { it.copy(lon = it.lon + 0.01) }, green = null)
    private var cartPaths: List<List<LatLng>> = emptyList()
    private val course get() = Course(7L, "Test Course", listOf(hole1, hole2), paths = cartPaths)

    private val locations = MutableSharedFlow<PlayerLocation>(extraBufferCapacity = 8)
    private val swings = MutableSharedFlow<SwingEvent>(extraBufferCapacity = 8)
    private val savedRounds = mutableListOf<Round>()
    private val sentToPhone = mutableListOf<RoundSnapshot>()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val inProgress = object : InProgressRoundStore {
        var snapshot: RoundSnapshot? = null
        override suspend fun save(snapshot: RoundSnapshot) { this.snapshot = snapshot }
        override suspend fun load() = snapshot
        override suspend fun clear() { snapshot = null }
    }

    private val courseRepository = object : CourseRepository {
        override suspend fun courses() = listOf(CourseSummary(7L, "Test Course", 2))
        override suspend fun course(osmId: Long) = course.takeIf { osmId == 7L }
        override suspend fun save(course: Course) = Unit
        override suspend fun delete(osmId: Long) = Unit
    }

    private val roundRepository = object : RoundRepository {
        override suspend fun save(round: Round) { savedRounds += round }
        override suspend fun get(id: String) = savedRounds.firstOrNull { it.id == id }
        override suspend fun trim() = Unit
    }

    private fun createSession(scope: CoroutineScope) = RoundSession(
        context = mockk(relaxed = true),
        scope = scope,
        courseRepository = courseRepository,
        imageryRepository = imageryRepository,
        roundRepository = roundRepository,
        inProgressStore = inProgress,
        locationSource = object : LocationSource { override fun locations() = locations },
        swingSource = object : SwingSource { override fun swings() = swings },
        haptics = mockk(relaxed = true),
        phoneSync = object : PhoneSync { override suspend fun sendRoundCopy(copy: RoundSnapshot) { sentToPhone += copy }; override suspend fun sendExercise(summary: ExerciseSummary) = Unit },
        exerciseRecorder = object : ExerciseRecorder { override suspend fun start(roundId: String) = Unit; override suspend fun finish() = Unit; override suspend fun abandon() = Unit },
        watchSettings = settingsRepository,
    )

    /** Hole images on the watch, by course and hole. Tests add them to stand for images the phone sends. */
    private val holeImages = mutableMapOf<Pair<Long, Int>, HoleImagery>()
    private val imageSaved = MutableSharedFlow<Pair<Long, Int>>(extraBufferCapacity = 8)

    private val imageryRepository = object : ImageryRepository {
        override suspend fun forHole(courseId: Long, holeRef: Int) = holeImages[courseId to holeRef]
        override suspend fun has(courseId: Long, holeRef: Int) = (courseId to holeRef) in holeImages
        override suspend fun save(courseId: Long, holeRef: Int, jpeg: ByteArray, boundsJson: String) = Unit
        override suspend fun deleteCourse(courseId: Long) = Unit
        override val saved = imageSaved
    }

    private fun imagery() = HoleImagery(mockk(relaxed = true), ImageBounds(0.0, 0.0, 1.0, 1.0, 1, 1))

    // The virtual player is on in these tests, as in a debug build that hasn't heard from the phone.
    private val watchSettings = MutableStateFlow(WatchSettings(simulateLocation = true))

    private val windRepository = InMemoryWindRepository()

    private val settingsRepository = object : WatchSettingsRepository {
        override val settings = watchSettings
        override suspend fun save(settings: WatchSettings) { watchSettings.value = settings }
    }

    private fun createViewModel(
        scope: CoroutineScope,
        session: RoundSession = createSession(scope),
        startingHole: Int = 1,
    ) = RoundViewModel(
        savedStateHandle = SavedStateHandle(mapOf<String, Any>(Routes.ARG_COURSE_ID to 7L, Routes.ARG_STARTING_HOLE to startingHole)),
        session = session,
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = MutableStateFlow(bagInUse).also { bagFlow = it }
            override suspend fun save(bag: ClubBag) = Unit
        },
        clubDistancesRepository = object : ClubDistancesRepository {
            override val distances: Flow<ClubDistances> = MutableStateFlow(ClubDistances())
            override suspend fun save(distances: ClubDistances) = Unit
        },
        headingSource = object : HeadingSource { override fun headingDegrees() = flowOf(0f) },
        simulation = SimulationController(),
        imageryRepository = imageryRepository,
        settingsRepository = settingsRepository,
        simulationMode = SimulationMode(settingsRepository),
        windRepository = windRepository,
    )

    private fun fix(position: LatLng) = PlayerLocation(position, accuracyMeters = 4f, timestampMs = System.currentTimeMillis() - 10_000L) // standing there for a while

    @Test
    fun showsTheHoleOnceThereIsAGpsFix() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        assertThat(viewModel.uiState.value.scene).isNull()

        locations.emit(fix(tee))

        val state = viewModel.uiState.value
        assertThat(state.loading).isFalse()
        assertThat(state.holeRef).isEqualTo(1)
        assertThat(state.scene).isNotNull()
        assertThat(state.scene!!.greenDistances!!.centerYards).isWithin(3.0).of(336.0)
    }

    @Test
    fun theMapDrawsTheImageOfTheHoleBeingPlayed() = runTest(dispatcher) {
        holeImages[7L to 1] = imagery()
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        assertThat(viewModel.uiState.value.imagery).isNotNull()
    }

    @Test
    fun anImageThatArrivesAfterTheRoundStartsAppearsOnTheMap() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        assertThat(viewModel.uiState.value.imagery).isNull()

        // The phone sends the image after the round.
        holeImages[7L to 1] = imagery()
        imageSaved.emit(7L to 1)

        assertThat(viewModel.uiState.value.imagery).isNotNull()
    }

    @Test
    fun anImageOfAnotherHoleDoesNotChangeTheMap() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        holeImages[7L to 5] = imagery()
        imageSaved.emit(7L to 5)

        assertThat(viewModel.uiState.value.imagery).isNull()
    }

    @Test
    fun theNextHolesImageIsReadyForTheWalkToItsTee() = runTest(dispatcher) {
        holeImages[7L to 2] = imagery()
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        assertThat(viewModel.uiState.value.imagery).isNull()
        assertThat(viewModel.uiState.value.nextImagery).isNotNull()
    }

    @Test
    fun theRecommendedClubFitsTheDistanceToThePin() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        // A 336 yard hole from the tee: the driver.
        assertThat(viewModel.uiState.value.recommendedClub).isEqualTo("Dr")

        viewModel.onAddShot()
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        locations.emit(fix(north(tee, 150.0)))
        assertThat(viewModel.uiState.value.recommendedClub).isEqualTo("5i")
    }

    @Test
    fun playsLikeCountsTheClimbToThePinInTheRecommendation() = runTest(dispatcher) {
        slopingFirstHole = true
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onAddShot()
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        locations.emit(fix(north(tee, 150.0)))
        // 150 m along a 300 m hole that climbs 20 m: 10 m (11 yd) still to climb.
        assertThat(viewModel.uiState.value.recommendedPlaysLike).isEqualTo(viewModel.uiState.value.yardsToPin!! + 11)

        watchSettings.value = WatchSettings(playsLike = false)
        assertThat(viewModel.uiState.value.recommendedPlaysLike).isNull()
    }

    @Test
    fun aRecommendedSwingHasItsNameCutShortForTheSmallScreen() = runTest(dispatcher) {
        val wedge = com.maphack.doublebogey.shared.club.Club("pw", "Pitching Wedge", "PW", 120).withSwing("Shortened half swing", 80)
        bagInUse = ClubBag(ClubBag.Default.clubs.map { if (it.id == "pw") wedge else it })
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onAddShot()
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)

        locations.emit(fix(north(tee, 234.0)))

        assertThat(viewModel.uiState.value.recommendedClub).isEqualTo("PW · Shortened…")
    }

    @Test
    fun theWindShowsWhileTheSettingIsOnAndGoesWhenThePhoneRemovesIt() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        assertThat(viewModel.uiState.value.windKind).isNull()

        windRepository.save(Wind(speedMetersPerSecond = 4.5, fromDegrees = 0.0))
        assertThat(viewModel.uiState.value.windSpeed).isEqualTo("10 mph")
        assertThat(viewModel.uiState.value.windKind).isNotNull()

        watchSettings.value = WatchSettings(showWind = false)
        assertThat(viewModel.uiState.value.windKind).isNull()
        watchSettings.value = WatchSettings(showWind = true)
        assertThat(viewModel.uiState.value.windKind).isNotNull()

        windRepository.save(null)
        assertThat(viewModel.uiState.value.windKind).isNull()
    }

    @Test
    fun nothingIsRecommendedWhenTheSettingIsOffOrNearTheGreenOrOnIt() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        assertThat(viewModel.uiState.value.recommendedClub).isNotNull()

        watchSettings.value = WatchSettings(recommendClub = false)
        assertThat(viewModel.uiState.value.recommendedClub).isNull()
        watchSettings.value = WatchSettings(recommendClub = true)
        assertThat(viewModel.uiState.value.recommendedClub).isNotNull()

        viewModel.onAddShot()
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        locations.emit(fix(north(tee, 295.0)))
        assertThat(viewModel.uiState.value.recommendedClub).isNull()

        viewModel.onMarkOnGreen()
        locations.emit(fix(north(tee, 150.0)))
        assertThat(viewModel.uiState.value.recommendedClub).isNull()
    }

    @Test
    fun nothingIsRecommendedWhileWalkingToTheTee() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)

        locations.emit(fix(north(tee, 150.0)))

        assertThat(viewModel.uiState.value.recommendedClub).isNull()
    }

    @Test
    fun penaltyStrokesShowOnTheMapAndAreScoredWithTheHole() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))

        viewModel.onAddPenaltyStrokes(1)
        viewModel.onAddPenaltyStrokes(2)
        assertThat(viewModel.uiState.value.penaltyStrokes).isEqualTo(3)

        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        // The ones added are scored, and the next hole starts with none.
        assertThat(session.state.value.round?.completedHoles?.single()?.penalties).isEqualTo(3)
        assertThat(viewModel.uiState.value.penaltyStrokes).isEqualTo(0)
        assertThat(viewModel.uiState.value.scorecard.first().strokes).isEqualTo(5)
    }

    @Test
    fun theSaveScreenCanChangeThePenaltyStrokes() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddPenaltyStrokes(1)

        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2, 0, penalties = 3)

        assertThat(session.state.value.round?.completedHoles?.single()?.penalties).isEqualTo(3)
    }

    @Test
    fun fixingAnEarlierHoleCanChangeItsPenaltyStrokesAndKeepsThemOtherwise() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddPenaltyStrokes(2)
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        assertThat(viewModel.uiState.value.scorecard.first().penalties).isEqualTo(2)

        viewModel.onEditScore(1, 0, 2)
        assertThat(session.state.value.round?.completedHoles?.single()?.penalties).isEqualTo(2)

        viewModel.onEditScore(1, 0, 2, penalties = 0)
        assertThat(session.state.value.round?.completedHoles?.single()?.penalties).isEqualTo(0)
    }

    @Test
    fun theMapSwitchesToTheNextHolesImageWhenTheNextHoleStarts() = runTest(dispatcher) {
        holeImages[7L to 1] = imagery()
        val second = imagery().also { holeImages[7L to 2] = it }
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        locations.emit(fix(hole2.tee))

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(second)
    }

    @Test
    fun aDetectedSwingAsksForTheClubThenTheRating() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        val confirm = viewModel.uiState.value.confirm
        assertThat(confirm?.step).isEqualTo(ConfirmStep.Club)
        // A 336 yard hole calls for the driver.
        assertThat(confirm?.suggestedClubId).isEqualTo("driver")

        viewModel.onClubSelected("driver")
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Rating)

        viewModel.onShotRated(ShotRating.Good)
        val state = viewModel.uiState.value
        assertThat(state.confirm).isNull()
        assertThat(state.shots).isEqualTo(1)
        assertThat(state.strokeNumber).isEqualTo(2)
    }

    @Test
    fun aSwingNobodyAnswersIsNotAShotAfterThirtySeconds() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNotNull()

        advanceTimeBy(29_000)
        runCurrent()
        assertThat(viewModel.uiState.value.confirm).isNotNull()
        advanceTimeBy(2_000)
        runCurrent()

        assertThat(viewModel.uiState.value.confirm).isNull()
        assertThat(viewModel.uiState.value.shots).isEqualTo(0)
    }

    @Test
    fun ratingAHitDoesNotRunOutOfTime() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        viewModel.onClubSelected("driver")

        advanceTimeBy(60_000)
        runCurrent()

        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Rating)
        viewModel.onShotRated(ShotRating.Good)
        assertThat(viewModel.uiState.value.shots).isEqualTo(1)
    }

    @Test
    fun aNewerSwingReplacesTheOneWaitingAndStartsAtTheClubs() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        val now = System.currentTimeMillis()
        swings.emit(SwingEvent(now, 1_800.0, 500))
        viewModel.onClubSelected("driver")
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Rating)

        swings.emit(SwingEvent(now + 5_000, 1_800.0, 500))

        assertThat(viewModel.uiState.value.confirm?.pendingCount).isEqualTo(1)
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Club)
        assertThat(session.state.value.tracking.pendingSwings.single().timestampMs).isEqualTo(now + 5_000)
        viewModel.onNotAShot()
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun afterTurningDownASwingThePlayerMustMoveSixMetersFirst() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        val now = System.currentTimeMillis()
        swings.emit(SwingEvent(now, 1_800.0, 500))
        viewModel.onNotAShot()

        swings.emit(SwingEvent(now + 10_000, 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNull()

        locations.emit(fix(north(tee, 7.0)))
        swings.emit(SwingEvent(now + 20_000, 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNotNull()
    }

    @Test
    fun walkingAwayWithoutChoosingAClubKeepsTheSwingAndTheShotGoesWhereItWasHit() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNotNull()

        locations.emit(fix(north(tee, 60.0)))

        assertThat(viewModel.uiState.value.confirm).isNotNull()
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)
        assertThat(session.state.value.round!!.shots.single().from).isEqualTo(tee)
    }

    @Test
    fun onlyTheLastOfTwoSwingsBecomesAShot() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        val now = System.currentTimeMillis()
        swings.emit(SwingEvent(now - 1_000L, 1_800.0, 500))
        swings.emit(SwingEvent(now, 1_900.0, 500))

        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)

        val shots = session.state.value.round!!.shots
        assertThat(shots).hasSize(1)
        assertThat(shots.single().timestampMs).isEqualTo(now)
    }

    @Test
    fun theShotIsPlacedWhereTheSwingWasDetectedNotWhereThePlayerStandsWhenTheyChooseTheClub() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        locations.emit(fix(north(tee, 4.0)))

        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)

        assertThat(session.state.value.round!!.shots.single().from).isEqualTo(tee)
    }

    @Test
    fun anUntrackedShotCountsAsAStrokeWithNoClubOrPositionAndTheNextShotIsNumberedAfterIt() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))

        viewModel.onAddUntrackedShot()

        val round = session.state.value.round!!
        assertThat(round.shots).isEmpty()
        assertThat(round.untrackedShots).isEqualTo(1)
        assertThat(viewModel.uiState.value.untrackedShots).isEqualTo(1)
        assertThat(viewModel.uiState.value.strokeNumber).isEqualTo(2)

        // Saving without touching the shots counter keeps it: 1 untracked + 2 putts.
        viewModel.onPuttsConfirmed(putts = 2)
        assertThat(session.state.value.round!!.completedHoles.single().strokes).isEqualTo(3)
    }

    @Test
    fun noSwingsAreSuggestedWhenAutomaticShotTrackingIsOff() = runTest(dispatcher) {
        watchSettings.value = watchSettings.value.copy(autoShotTracking = false)
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))

        assertThat(viewModel.uiState.value.confirm).isNull()
        // A shot can still be added by hand.
        viewModel.onAddShot()
        assertThat(viewModel.uiState.value.confirm).isNotNull()
    }

    @Test
    fun noSwingsAreSuggestedAfterTheBallIsMarkedForPutting() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)
        locations.emit(fix(north(tee, 280.0)))
        viewModel.onBallHere()

        swings.emit(SwingEvent(System.currentTimeMillis() + 120_000, 1_800.0, 500))

        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun noSwingsAreSuggestedWhileWalkingToTheNextTee() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        locations.emit(fix(north(hole2.tee, 100.0)))

        swings.emit(SwingEvent(System.currentTimeMillis(), 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNull()

        locations.emit(fix(hole2.tee))
        swings.emit(SwingEvent(System.currentTimeMillis() + 60_000, 1_800.0, 500))
        assertThat(viewModel.uiState.value.confirm).isNotNull()
    }

    @Test
    fun aPracticeSwingIsDiscarded() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))

        viewModel.onNotAShot()

        assertThat(viewModel.uiState.value.confirm).isNull()
        assertThat(viewModel.uiState.value.shots).isEqualTo(0)
    }

    @Test
    fun savingPuttsMovesToTheNextHoleAndPointsToItsTee() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)

        locations.emit(fix(north(tee, 310.0)))
        assertThat(viewModel.uiState.value.onGreen).isTrue()

        viewModel.onPuttsConfirmed(2)

        // The round is on the next hole at once, and the player is on the way to its tee.
        val state = viewModel.uiState.value
        assertThat(state.onGreen).isFalse()
        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.nextTee?.holeRef).isEqualTo(2)
        assertThat(state.nextTee?.scene?.yardsToTee).isGreaterThan(0)
    }

    /** A cart path from the green of hole 1 south to the first tee's latitude, then east to the tee of hole 2. */
    private fun withACartPathToTheNextTee() {
        val green = north(tee, 300.0)
        cartPaths = listOf(listOf(green, tee, tee.copy(lon = tee.lon + 0.01)))
    }

    private suspend fun finishHoleOneAndWalk(scope: CoroutineScope): RoundViewModel {
        val viewModel = createViewModel(scope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)
        locations.emit(fix(north(tee, 310.0)))
        viewModel.onPuttsConfirmed(2)
        return viewModel
    }

    @Test
    fun theWalkToTheNextTeeFollowsACartPathWhenTheCourseHasOne() = runTest(dispatcher) {
        withACartPathToTheNextTee()

        val scene = finishHoleOneAndWalk(backgroundScope).uiState.value.nextTee!!.scene

        assertThat(scene.route.size).isAtLeast(3)
        // The walk is the length of the path, a good deal more than the straight line to the tee.
        assertThat(scene.yardsToTee).isGreaterThan(1_200)
    }

    @Test
    fun theWalkStaysStraightWhenThePhoneTurnsPathsOffOrTheCourseHasNone() = runTest(dispatcher) {
        withACartPathToTheNextTee()
        watchSettings.value = WatchSettings(walkOnPaths = false)
        val off = finishHoleOneAndWalk(backgroundScope).uiState.value.nextTee!!.scene
        assertThat(off.route).isEmpty()
        assertThat(off.yardsToTee).isLessThan(1_100)
    }

    @Test
    fun theBallCanBeMarkedNearTheGreenAndTheDistancesGoQuietCloseToIt() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)

        locations.emit(fix(north(tee, 280.0)))
        assertThat(viewModel.uiState.value.canMarkBall).isTrue()
        assertThat(viewModel.uiState.value.closeToGreen).isFalse()

        viewModel.onBallHere()
        assertThat(viewModel.uiState.value.canMarkBall).isFalse()

        locations.emit(fix(north(tee, 300.0)))
        assertThat(viewModel.uiState.value.closeToGreen).isTrue()
    }

    @Test
    fun gettingToTheTeeEndsTheWalkToIt() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        assertThat(viewModel.uiState.value.nextTee).isNotNull()

        locations.emit(fix(hole2.tee))

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.nextTee).isNull()
    }

    @Test
    fun onceAtTheTeeAWanderingFixDoesNotBringTheWalkBack() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        locations.emit(fix(hole2.tee))

        locations.emit(fix(north(hole2.tee, 40.0)))

        assertThat(viewModel.uiState.value.nextTee).isNull()
    }

    @Test
    fun finishingTheLastHoleSavesTheRound() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        locations.emit(fix(hole2.tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(3)

        val roundId = viewModel.uiState.value.finishedRoundId
        assertThat(roundId).isNotNull()
        assertThat(savedRounds.single().totalStrokes).isEqualTo(5)
        // The watch's last copy tells the phone that the round is complete.
        assertThat(sentToPhone.last().roundId).isEqualTo(roundId)
        assertThat(sentToPhone.last().complete).isTrue()
    }

    @Test
    fun aRoundInProgressCanBeResumedAfterTheSessionIsLost() = runTest(dispatcher) {
        val first = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        first.onClubSelected("driver")
        first.onShotRated(ShotRating.Good)
        assertThat(inProgress.snapshot?.shots).hasSize(1)

        // The process is killed. A new session picks the round up from storage.
        val secondSession = createSession(backgroundScope)
        assertThat(secondSession.resume()).isTrue()

        val round = secondSession.state.value.round!!
        assertThat(round.shots).hasSize(1)
        assertThat(round.shots.single().clubId).isEqualTo("driver")
        assertThat(round.currentHole.ref).isEqualTo(1)
    }

    @Test
    fun finishingARoundClearsTheSavedProgress() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)
        locations.emit(fix(hole2.tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)

        assertThat(inProgress.snapshot).isNull()
    }

    /** The bag the view model gets. A test can give it a club with swings. */
    private var bagInUse = ClubBag.Default

    /** The view model's bag, so a test can change it after the round has started, as the phone does when its player edits the bag. */
    private var bagFlow = MutableStateFlow(ClubBag.Default)

    @Test
    fun aSwingAddedToAClubOnThePhoneMidRoundIsAskedForRightAway() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()

        // The phone's player adds swings to the pitching wedge after the watch has the round open.
        val wedge = com.maphack.doublebogey.shared.club.Club("pw", "Pitching Wedge", "PW", 120).withSwing("Half swing", 80)
        bagFlow.value = ClubBag(ClubBag.Default.clubs.map { if (it.id == "pw") wedge else it })
        viewModel.onClubSelected("pw")

        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Swing)
    }

    private fun withWedgeSwings() {
        val wedge = com.maphack.doublebogey.shared.club.Club("pw", "Pitching Wedge", "PW", 120).withSwing("Half swing", 80).withSwing("Mini swing", 40)
        bagInUse = ClubBag(ClubBag.Default.clubs.map { if (it.id == "pw") wedge else it })
    }

    @Test
    fun aClubWithSwingsAsksWhichSwingBeforeTheRating() = runTest(dispatcher) {
        withWedgeSwings()
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()

        viewModel.onClubSelected("pw")
        val swing = viewModel.uiState.value.confirm!!
        assertThat(swing.step).isEqualTo(ConfirmStep.Swing)
        assertThat(swing.selectedClub?.swings?.map { it.name }).containsExactly("Half swing", "Mini swing").inOrder()

        viewModel.onSwingSelected("half-swing")
        val rating = viewModel.uiState.value.confirm!!
        assertThat(rating.step).isEqualTo(ConfirmStep.Rating)
        assertThat(rating.selectedSwing?.name).isEqualTo("Half swing")

        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        val shot = session.state.value.round?.shots?.single()
        assertThat(shot?.clubId).isEqualTo("pw")
        assertThat(shot?.swingId).isEqualTo("half-swing")
    }

    @Test
    fun aFullSwingIsAShotWithNoSwingAndAClubWithNoSwingsDoesntAsk() = runTest(dispatcher) {
        withWedgeSwings()
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()
        viewModel.onClubSelected("pw")
        viewModel.onSwingSelected(null)
        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        assertThat(session.state.value.round?.shots?.single()?.swingId).isNull()

        viewModel.onAddShot()
        viewModel.onClubSelected("7i")
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Rating)
    }

    @Test
    fun backGoesFromTheRatingToTheSwingAndFromTheSwingToTheClubs() = runTest(dispatcher) {
        withWedgeSwings()
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onAddShot()
        viewModel.onClubSelected("pw")
        viewModel.onSwingSelected("mini-swing")

        viewModel.onBackToClubs()
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Swing)
        assertThat(viewModel.uiState.value.confirm?.selectedSwing).isNull()

        viewModel.onBackToClubs()
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Club)
        assertThat(viewModel.uiState.value.confirm?.selectedClub).isNull()
    }

    @Test
    fun withRatingOffPickingTheSwingAsksToConfirmThenSavesAGoodHit() = runTest(dispatcher) {
        withWedgeSwings()
        watchSettings.value = WatchSettings(rateHits = false)
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()

        viewModel.onClubSelected("pw")
        // The club alone doesn't confirm a club with swings.
        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Swing)
        viewModel.onSwingSelected("mini-swing")

        // The swing leads to the screen that confirms the shot, and nothing is saved until the player agrees.
        val confirm = viewModel.uiState.value.confirm!!
        assertThat(confirm.step).isEqualTo(ConfirmStep.Rating)
        assertThat(confirm.rateHits).isFalse()
        assertThat(confirm.selectedSwing?.name).isEqualTo("Mini swing")
        assertThat(session.state.value.round?.shots).isEmpty()

        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)
        val shot = session.state.value.round?.shots?.single()
        assertThat(shot?.swingId).isEqualTo("mini-swing")
        assertThat(shot?.rating).isEqualTo(com.maphack.doublebogey.shared.round.ShotRating.Good)
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun withRatingOffPickingAClubAsksToConfirmBeforeSavingAGoodHit() = runTest(dispatcher) {
        watchSettings.value = WatchSettings(rateHits = false)
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()

        viewModel.onClubSelected("7i")

        // The shot waits for the player's answer.
        val confirm = viewModel.uiState.value.confirm!!
        assertThat(confirm.step).isEqualTo(ConfirmStep.Rating)
        assertThat(confirm.rateHits).isFalse()
        assertThat(confirm.selectedClub?.id).isEqualTo("7i")
        assertThat(session.state.value.round?.shots).isEmpty()

        viewModel.onShotRated(com.maphack.doublebogey.shared.round.ShotRating.Good)

        assertThat(session.state.value.round?.shots?.single()?.rating).isEqualTo(com.maphack.doublebogey.shared.round.ShotRating.Good)
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun withRatingOffChangingTheClubGoesBackToTheClubsAndSavesNothing() = runTest(dispatcher) {
        watchSettings.value = WatchSettings(rateHits = false)
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        viewModel.onAddShot()
        viewModel.onClubSelected("7i")

        viewModel.onBackToClubs()

        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Club)
        assertThat(viewModel.uiState.value.confirm?.selectedClub).isNull()
        assertThat(session.state.value.round?.shots).isEmpty()
    }

    @Test
    fun addingAShotLeavesTheRoundAloneUntilAClubIsPicked() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))

        viewModel.onAddShot()
        assertThat(viewModel.uiState.value.confirm).isNotNull()
        assertThat(session.state.value.tracking.pendingSwings).isEmpty()
        assertThat(session.state.value.round?.shots).isEmpty()

        // Backing out of the picker leaves nothing behind.
        viewModel.onNotAShot()
        assertThat(viewModel.uiState.value.confirm).isNull()
        assertThat(session.state.value.round?.shots).isEmpty()
    }

    @Test
    fun tappingASpotMeasuresToItAndTappingNowhereNearTheHoleIsIgnored() = runTest(dispatcher) {
        watchSettings.value = WatchSettings(tapToMeasure = true)
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        viewModel.onTargetChanged(north(tee, 100.0))
        val measure = viewModel.uiState.value.measure
        assertThat(measure).isNotNull()
        assertThat(measure!!.yardsFromPlayer).isEqualTo(109)
        assertThat(measure.yardsToAim).isGreaterThan(150)

        // Far from the hole's ground, a tap leaves the target where it was.
        viewModel.onTargetChanged(LatLng(tee.lat + 0.05, tee.lon))
        assertThat(viewModel.uiState.value.measure?.yardsFromPlayer).isEqualTo(109)

        viewModel.onTargetChanged(null)
        assertThat(viewModel.uiState.value.measure).isNull()
    }

    @Test
    fun theWalkToTheNextTeeAndTheDisplayChoicesFollowThePhonesSettings() = runTest(dispatcher) {
        watchSettings.value = WatchSettings(showWalkToTee = false, useMeters = true, showShotMarkers = false, mapAutoReturn = false, keepScreenOn = true)
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)
        locations.emit(fix(north(tee, 310.0)))
        viewModel.onPuttsConfirmed(2)

        // On the next hole, with the walk turned off: the map shows at once.
        val state = viewModel.uiState.value
        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.nextTee).isNull()
        assertThat(state.unit).isEqualTo(DistanceUnit.Meters)
        assertThat(state.showShotMarkers).isFalse()
        assertThat(state.mapAutoReturn).isFalse()
        assertThat(state.keepScreenOn).isTrue()
    }

    @Test
    fun tapToMeasureIsOffUntilThePhoneTurnsItOnAndTurningItOffClearsTheSpot() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        assertThat(viewModel.uiState.value.tapToMeasure).isFalse()
        viewModel.onTargetChanged(north(tee, 100.0))
        assertThat(viewModel.uiState.value.measure).isNull()

        watchSettings.value = WatchSettings(tapToMeasure = true)
        viewModel.onTargetChanged(north(tee, 100.0))
        assertThat(viewModel.uiState.value.measure).isNotNull()

        watchSettings.value = WatchSettings(tapToMeasure = false)
        assertThat(viewModel.uiState.value.measure).isNull()
    }

    @Test
    fun aRoundThePhoneEndedClosesOutWhateverTheWatchWasShowing() = runTest(dispatcher) {
        val session = createSession(backgroundScope)
        val viewModel = createViewModel(backgroundScope, session)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)
        locations.emit(fix(north(tee, 250.0)))
        swings.emit(SwingEvent(System.currentTimeMillis() + 60_000L, 900.0, 700))
        // The watch has a swing waiting to be confirmed.
        assertThat(viewModel.uiState.value.confirm).isNotNull()
        val round = session.state.value.round!!

        val ended = RoundMerge.revised(RoundEngine.endRound(round), Device.Phone, nowMs = 9_000L, seenRevision = 100)
        session.onPhoneCopy(RoundEngine.snapshot(ended))

        val state = viewModel.uiState.value
        assertThat(state.finishedRoundId).isNotNull()
        assertThat(state.onGreen).isFalse()
        assertThat(state.confirm).isNull()
    }

    @Test
    fun theScorecardListsEveryHoleAndWhereItStands() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        assertThat(viewModel.uiState.value.scorecard.map { it.status }).containsExactly(RowStatus.Current, RowStatus.Upcoming).inOrder()

        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)

        val rows = viewModel.uiState.value.scorecard
        assertThat(rows.map { it.status }).containsExactly(RowStatus.Played, RowStatus.Current).inOrder()
        assertThat(rows[0].putts).isEqualTo(2)
        assertThat(rows[0].strokes).isEqualTo(2)
        assertThat(rows[0].editable).isTrue()
        assertThat(rows[1].editable).isFalse()
    }

    @Test
    fun aLaterHoleCanBeMadeTheHoleInPlayAndTheHoleLeftBehindIsMarkedSkipped() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        viewModel.onGoToHole(2)

        val state = viewModel.uiState.value
        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.scorecard.map { it.status }).containsExactly(RowStatus.Skipped, RowStatus.Current).inOrder()
        assertThat(state.scorecard[0].strokes).isNull()
        assertThat(state.scorecard[0].editable).isTrue()
    }

    @Test
    fun aSkippedHoleCanGetAScoreLater() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onGoToHole(2)

        viewModel.onEditScore(holeRef = 1, shots = 3, putts = 2)

        val first = viewModel.uiState.value.scorecard[0]
        assertThat(first.status).isEqualTo(RowStatus.Played)
        assertThat(first.strokes).isEqualTo(5)
        // The round stayed on hole 2.
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
    }

    @Test
    fun fixingAnEarlierScoreReplacesIt() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()
        viewModel.onPuttsConfirmed(2)

        viewModel.onEditScore(holeRef = 1, shots = 4, putts = 3)

        assertThat(viewModel.uiState.value.scorecard[0].strokes).isEqualTo(7)
    }

    @Test
    fun shotsAddedOnTheGreenScreenCountAsStrokes() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        viewModel.onMarkOnGreen()

        // The watch recorded no shots, and the player says there were 3.
        viewModel.onPuttsConfirmed(2, strokeAdjustment = 3)

        assertThat(viewModel.uiState.value.scorecard[0].strokes).isEqualTo(5)
    }

    @Test
    fun theImageOfTheWholeCourseTheWatchGotIsUsedAsABackdrop() = runTest(dispatcher) {
        val whole = imagery()
        holeImages[7L to com.maphack.doublebogey.shared.imagery.OVERVIEW_IMAGERY_REF] = whole
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))

        assertThat(viewModel.uiState.value.backdrop).isSameInstanceAs(whole)
    }

    @Test
    fun aShotTakenShowsOnTheMapWithItsClub() = runTest(dispatcher) {
        val viewModel = createViewModel(backgroundScope)
        locations.emit(fix(tee))
        swings.emit(SwingEvent(System.currentTimeMillis(), 900.0, 700))
        viewModel.onClubSelected("driver")
        viewModel.onShotRated(ShotRating.Good)

        assertThat(viewModel.uiState.value.shotMarkers.map { it.label }).containsExactly("Dr")
    }
}
