package com.maphack.doublebogey.phone.round

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.holemap.HoleImagery
import com.maphack.doublebogey.phone.data.bag.ClubBagRepository
import com.maphack.doublebogey.phone.data.course.HoleImageryLoader
import com.maphack.doublebogey.phone.data.location.LocationSimulator
import com.maphack.doublebogey.phone.data.location.PlayerLocation
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.data.location.CompassHeading
import com.maphack.doublebogey.phone.data.location.HeadingSource
import com.maphack.doublebogey.phone.data.location.PlayerLocationSource
import com.maphack.doublebogey.phone.data.round.RoundRepository
import com.maphack.doublebogey.phone.round.session.RoundSession
import com.maphack.doublebogey.phone.round.session.SessionState
import com.maphack.doublebogey.phone.sync.WatchConnection
import com.maphack.doublebogey.phone.sync.WatchDebugLink
import com.maphack.doublebogey.shared.club.ClubBag
import com.maphack.doublebogey.shared.geo.DistanceUnit
import com.maphack.doublebogey.shared.geo.Geo
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.imagery.ImageBounds
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.round.Round
import com.maphack.doublebogey.shared.round.HoleTracker
import com.maphack.doublebogey.shared.round.HoleTracking
import com.maphack.doublebogey.shared.round.LiveRound
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.shared.round.RoundState
import com.maphack.doublebogey.shared.round.ShotRating
import com.maphack.doublebogey.phone.sync.WindFeed
import com.maphack.doublebogey.shared.weather.Wind
import com.maphack.doublebogey.shared.weather.WindKind
import io.mockk.coEvery
import io.mockk.every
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

    private fun hole(ref: Int, lengthMeters: Double = 300.0, par: Int? = 4): Hole {
        val start = tee.copy(lon = tee.lon + ref * 0.01)
        val green = north(start, lengthMeters)
        return Hole(
            ref = ref,
            line = listOf(start, green),
            par = par,
            green = listOf(
                green.copy(lon = green.lon - 0.0001), green.copy(lon = green.lon + 0.0001),
                north(green, 15.0).copy(lon = green.lon + 0.0001), north(green, 15.0).copy(lon = green.lon - 0.0001),
            ),
        )
    }

    private var course = Course(5L, "Test Course", listOf(hole(1), hole(2), hole(3)))

    /** The test course with hole 1 rising 20 m from the tee to the green, so a player halfway up has 10 m still to climb. */
    private fun withASlopingFirstHole() {
        course = course.copy(holes = course.holes.map {
            if (it.ref == 1) it.copy(elevation = com.maphack.doublebogey.shared.model.HoleElevation(listOf(50.0, 70.0), resolutionMeters = 1)) else it
        })
    }

    private val dispatcher = UnconfinedTestDispatcher()
    private val sessionState = MutableStateFlow(SessionState())
    private val session = mockk<RoundSession>(relaxed = true).also {
        io.mockk.every { it.state } returns sessionState
        coEvery { it.resume() } returns true
    }
    private val locations = MutableSharedFlow<PlayerLocation>(extraBufferCapacity = 8)
    private val headings = MutableSharedFlow<CompassHeading>(replay = 1, extraBufferCapacity = 8)
    private val connection = MutableStateFlow(false)
    private val savedRounds = mutableListOf<Round>()
    private val images = mutableMapOf<Pair<Long, Int>, HoleImagery>()
    private var overviewImage: HoleImagery? = null
    private val imageryUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    private val simulator = LocationSimulator()
    private val appSettings = MutableStateFlow(AppSettings())
    private val wind = MutableStateFlow<Wind?>(null)
    private val windFeed = mockk<WindFeed> { every { this@mockk.wind } returns this@RoundViewModelTest.wind }
    private val sentPositions = mutableListOf<LatLng>()

    /** The bag the view model gets. A test can give it a club with swings. */
    private var bagInUse = ClubBag.Default

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = RoundViewModel(
        session = session,
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = MutableStateFlow(bagInUse)
            override suspend fun save(bag: ClubBag) = Unit
        },
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) { savedRounds += round }
            override suspend fun get(id: String) = savedRounds.firstOrNull { it.id == id }
            override suspend fun all() = savedRounds.toList()
            override suspend fun delete(id: String) = Unit
        },
        imageryLoader = object : HoleImageryLoader {
            override suspend fun forHole(courseId: Long, holeRef: Int) = images[courseId to holeRef]
            override suspend fun overview(courseId: Long) = overviewImage
            override val updates: Flow<Unit> = imageryUpdates
        },
        locationSource = object : PlayerLocationSource { override fun locations() = locations },
        headingSource = object : HeadingSource { override fun headings() = headings },
        watchConnection = object : WatchConnection { override fun connected() = connection },
        simulator = simulator,
        appSettings = object : AppSettingsRepository {
            override val settings = appSettings
            override suspend fun save(settings: AppSettings) { appSettings.value = settings }
        },
        watchDebugLink = object : WatchDebugLink {
            override suspend fun sendPosition(position: LatLng) { sentPositions += position }
        },
        windFeed = windFeed,
    )

    private fun startRound(startingHole: Int = 1): LiveRound =
        LiveRound(RoundEngine.start(course, startingHole, "r1", 0L)).also { sessionState.value = SessionState(round = it.round) }

    /** Changes the round itself. */
    private fun update(change: (RoundState) -> RoundState) {
        sessionState.value = sessionState.value.copy(round = change(sessionState.value.round!!))
    }

    /** Changes what the phone knows about the player. */
    private fun track(change: (HoleTracking) -> HoleTracking) {
        sessionState.value = sessionState.value.copy(tracking = change(sessionState.value.tracking))
    }

    /** Changes the round and what the phone knows about the player together. */
    private fun updateLive(change: (LiveRound) -> LiveRound) {
        val current = sessionState.value
        val next = change(LiveRound(current.round!!, current.tracking))
        sessionState.value = current.copy(round = next.round, tracking = next.tracking)
    }

    private fun LiveRound.at(position: LatLng) = copy(tracking = tracking.copy(position = position))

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
    fun theMapCanLookAtEarlierHolesAndComeBack() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 2) }
        val viewModel = createViewModel()

        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.isCurrentHole).isFalse()
        assertThat(viewModel.uiState.value.editingPastHole).isTrue()
        assertThat(viewModel.uiState.value.currentHoleRef).isEqualTo(3)
        assertThat(viewModel.uiState.value.canGoToPreviousHole).isTrue()

        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(1)
        assertThat(viewModel.uiState.value.canGoToPreviousHole).isFalse()

        viewModel.onBackToCurrentHole()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(3)
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
        assertThat(viewModel.uiState.value.editingPastHole).isFalse()
    }
    @Test
    fun anotherHoleOnTheMapGoesBackToTheHoleInPlayAfterAMinuteWithoutATouch() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 2) }
        val viewModel = createViewModel()
        viewModel.onPreviousHole()

        dispatcher.scheduler.advanceTimeBy(60_000L - 1)
        dispatcher.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.isCurrentHole).isFalse()

        // A touch starts the minute over.
        viewModel.onPuttsChanged(1)
        dispatcher.scheduler.advanceTimeBy(60_000L - 1)
        dispatcher.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.isCurrentHole).isFalse()

        dispatcher.scheduler.advanceTimeBy(2)
        dispatcher.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
    }

    @Test
    fun goingForwardFromAnEarlierHoleBackToTheCurrentOneFollowsItAgain() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 1) }
        val viewModel = createViewModel()
        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.isCurrentHole).isFalse()

        viewModel.onNextHole()

        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
        verify(exactly = 0) { session.goToHole(any()) }
    }
    @Test
    fun theMapFollowsThePlayerToTheNextHole() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 1) }
        val viewModel = createViewModel()
        viewModel.onPreviousHole()

        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it), putts = 2) }

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(3)
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
    }
    @Test
    fun theImageOfTheHoleOnTheMapIsLoaded() = runTest(dispatcher) {
        val first = imagery().also { images[5L to 1] = it }
        val second = imagery().also { images[5L to 2] = it }
        startRound()
        update { it.copy(holeIndex = 1) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(second)

        viewModel.onPreviousHole()

        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(first)
    }
    @Test
    fun aHoleWithoutAnImageHasNone() = runTest(dispatcher) {
        startRound()

        assertThat(createViewModel().uiState.value.imagery).isNull()
    }

    @Test
    fun theMapTakesUpAnImageThatArrivesAfterTheRoundStarted() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.imagery).isNull()
        assertThat(viewModel.uiState.value.backdrop).isNull()

        // The tiles finish downloading while the round is played.
        val first = imagery().also { images[5L to 1] = it }
        val whole = imagery().also { overviewImage = it }
        imageryUpdates.emit(Unit)

        assertThat(viewModel.uiState.value.imagery).isSameInstanceAs(first)
        assertThat(viewModel.uiState.value.backdrop).isSameInstanceAs(whole)
    }

    @Test
    fun addingAShotAsksForTheClubThenTheRating() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.confirm).isNull()

        viewModel.onAddShot()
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
        verify { session.addShot("driver", ShotRating.Good, tee, any()) }
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun ratingUsesTheSuggestedClubWhenNoneWasPicked() = runTest(dispatcher) {
        startRound()
        val spot = north(tee.copy(lon = tee.lon + 0.01), 170.0)
        track { it.copy(position = spot) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onShotRated(ShotRating.Good)

        verify { session.addShot("7i", ShotRating.Good, spot, any()) }
    }

    @Test
    fun aPickedClubWinsOverTheSuggestion() = runTest(dispatcher) {
        startRound()
        val spot = north(tee.copy(lon = tee.lon + 0.01), 170.0)
        track { it.copy(position = spot) }
        val viewModel = createViewModel()
        viewModel.onAddShot()
        viewModel.onClubSelected("pw")

        viewModel.onShotRated(ShotRating.Bad)

        verify { session.addShot("pw", ShotRating.Bad, spot, any()) }
    }

    private val wedgeWithSwings = com.maphack.doublebogey.shared.club.Club("pw", "Pitching Wedge", "PW", 120)
        .withSwing("Half swing", 80).withSwing("Mini swing", 40)

    private fun withWedgeSwings() {
        bagInUse = ClubBag(ClubBag.Default.clubs.map { if (it.id == "pw") wedgeWithSwings else it })
    }

    @Test
    fun aClubWithSwingsSuggestsTheSwingThatFitsTheDistanceAndUsesItUnlessAnotherIsPicked() = runTest(dispatcher) {
        withWedgeSwings()
        startRound()
        // About 80 yards from the green.
        val spot = north(tee.copy(lon = tee.lon + 0.01), 234.0)
        track { it.copy(position = spot) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        val confirm = viewModel.uiState.value.confirm!!
        assertThat(confirm.suggestedClubId).isEqualTo("pw")
        assertThat(confirm.suggestedSwingId).isEqualTo("half-swing")
        assertThat(confirm.clubs.first { it.id == "pw" }.swings.map { it.name }).containsExactly("Half swing", "Mini swing").inOrder()

        // Rating with nothing picked uses the suggested club and swing.
        viewModel.onShotRated(ShotRating.Good)
        verify { session.addShot("pw", ShotRating.Good, spot, any(), "half-swing") }
    }

    @Test
    fun aPickedSwingWinsOverTheSuggestedOneAndAFullSwingIsNoSwing() = runTest(dispatcher) {
        withWedgeSwings()
        startRound()
        val spot = north(tee.copy(lon = tee.lon + 0.01), 234.0)
        track { it.copy(position = spot) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onSwingSelected("mini-swing")
        assertThat(viewModel.uiState.value.confirm?.swingPicked).isTrue()
        viewModel.onShotRated(ShotRating.Good)
        verify { session.addShot("pw", ShotRating.Good, spot, any(), "mini-swing") }

        viewModel.onAddShot()
        viewModel.onClubSelected("pw")
        viewModel.onSwingSelected(null)
        viewModel.onShotRated(ShotRating.Bad)
        verify { session.addShot("pw", ShotRating.Bad, spot, any(), null) }
    }

    @Test
    fun pickingAnotherClubDropsTheSwingAndTheSuggestedSwingBelongsToTheSuggestedClubOnly() = runTest(dispatcher) {
        withWedgeSwings()
        startRound()
        val spot = north(tee.copy(lon = tee.lon + 0.01), 234.0)
        track { it.copy(position = spot) }
        val viewModel = createViewModel()
        viewModel.onAddShot()
        viewModel.onSwingSelected("mini-swing")

        viewModel.onClubSelected("gw")
        assertThat(viewModel.uiState.value.confirm?.swingPicked).isFalse()
        viewModel.onShotRated(ShotRating.Good)

        verify { session.addShot("gw", ShotRating.Good, spot, any(), null) }
    }

    /** Hole 1's tee. */
    private val holeTee get() = course.holes[0].tee

    private fun withAShotTaken() = update { RoundEngine.addShot(it, "driver", ShotRating.Good, holeTee, 1_000L) }

    @Test
    fun theRecommendedClubFitsTheDistanceToThePin() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = holeTee) }
        val viewModel = createViewModel()
        // A 336 yard hole from the tee: the driver.
        assertThat(viewModel.uiState.value.recommendation?.club).isEqualTo("Dr")

        withAShotTaken()
        track { it.copy(position = north(holeTee, 150.0)) }
        assertThat(viewModel.uiState.value.recommendation?.club).isEqualTo("5i")
    }

    @Test
    fun playsLikeCountsTheClimbToThePinInTheRecommendation() = runTest(dispatcher) {
        withASlopingFirstHole()
        startRound()
        withAShotTaken()
        track { it.copy(position = north(holeTee, 150.0)) }
        val rec = createViewModel().uiState.value.recommendation!!
        // 150 m along a 300 m hole that climbs 20 m: 10 m (11 yd) still to climb.
        assertThat(rec.adjustmentYards).isEqualTo(11)
        assertThat(rec.playsLikeYards).isEqualTo(rec.yardsToPin + 11)
    }

    @Test
    fun theRecommendationIsTheFlatDistanceWhenPlaysLikeIsOff() = runTest(dispatcher) {
        appSettings.value = AppSettings(playsLike = false)
        withASlopingFirstHole()
        startRound()
        withAShotTaken()
        track { it.copy(position = north(holeTee, 150.0)) }
        val rec = createViewModel().uiState.value.recommendation!!
        assertThat(rec.playsLikeYards).isNull()
        assertThat(rec.adjustmentYards).isNull()
    }

    @Test
    fun aHoleWithoutHeightsRecommendsFromTheFlatDistance() = runTest(dispatcher) {
        startRound()
        withAShotTaken()
        track { it.copy(position = north(holeTee, 150.0)) }
        assertThat(createViewModel().uiState.value.recommendation!!.playsLikeYards).isNull()
    }

    @Test
    fun aRecommendedClubCanBeASwing() = runTest(dispatcher) {
        withWedgeSwings()
        startRound()
        withAShotTaken()
        track { it.copy(position = north(holeTee, 234.0)) }

        assertThat(createViewModel().uiState.value.recommendation?.club).isEqualTo("PW · Half swing")
    }

    @Test
    fun theWindIsNamedForTheWayTheHoleRuns() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = holeTee) }
        // The test holes run north from the tee: wind from the north is in the player's face.
        wind.value = Wind(speedMetersPerSecond = 4.5, fromDegrees = 0.0)

        assertThat(createViewModel().uiState.value.wind).isEqualTo(WindState("10 mph", WindKind.Headwind, towardDegrees = 180f))
    }

    @Test
    fun theWindIsInKilometersWhenDistancesAreInMeters() = runTest(dispatcher) {
        appSettings.value = AppSettings(useMeters = true)
        startRound()
        track { it.copy(position = holeTee) }
        wind.value = Wind(speedMetersPerSecond = 4.5, fromDegrees = 180.0)

        assertThat(createViewModel().uiState.value.wind).isEqualTo(WindState("16 km/h", WindKind.Tailwind, towardDegrees = 0f))
    }

    @Test
    fun noWindShowsWhenTheSettingIsOffOrNoneIsKnown() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = holeTee) }
        assertThat(createViewModel().uiState.value.wind).isNull()

        wind.value = Wind(4.5, 0.0)
        appSettings.value = AppSettings(showWind = false)
        assertThat(createViewModel().uiState.value.wind).isNull()
    }

    @Test
    fun nothingIsRecommendedWhenTheSettingIsOff() = runTest(dispatcher) {
        appSettings.value = AppSettings(recommendClub = false)
        startRound()
        track { it.copy(position = holeTee) }

        assertThat(createViewModel().uiState.value.recommendation?.club).isNull()
    }

    @Test
    fun nothingIsRecommendedWithoutAPositionOrWhileWalkingToTheTee() = runTest(dispatcher) {
        startRound()
        assertThat(createViewModel().uiState.value.recommendation?.club).isNull()

        track { it.copy(position = north(holeTee, 150.0)) }
        assertThat(createViewModel().uiState.value.recommendation?.club).isNull()
    }

    @Test
    fun nothingIsRecommendedCloseToTheGreenOnItOrWhilePutting() = runTest(dispatcher) {
        startRound()
        withAShotTaken()
        track { it.copy(position = north(holeTee, 150.0)) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.recommendation?.club).isNotNull()

        // Within 10 yards of the green.
        track { it.copy(position = north(holeTee, 295.0)) }
        assertThat(viewModel.uiState.value.recommendation?.club).isNull()

        // The player said where the ball is, and is putting.
        track { it.copy(position = north(holeTee, 270.0), ballAt = north(holeTee, 270.0)) }
        assertThat(viewModel.uiState.value.recommendation?.club).isNull()
    }

    @Test
    fun ratingDoesNothingWithoutAShotBeingAdded() = runTest(dispatcher) {
        startRound()

        createViewModel().onShotRated(ShotRating.Good)

        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
    }

    @Test
    fun theSuggestedClubFitsTheDistanceToThePin() = runTest(dispatcher) {
        startRound()
        // The green's center is about 7.5 m past the hole's end. A spot 137.5 m short of it is about 150 yards out.
        track { it.copy(position = north(tee.copy(lon = tee.lon + 0.01), 170.0)) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        assertThat(viewModel.uiState.value.confirm?.suggestedClubId).isEqualTo("7i")
    }

    @Test
    fun onlyTheFirstShotOfAHoleSuggestsTheDriver() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()
        viewModel.onAddShot()
        assertThat(viewModel.uiState.value.confirm?.suggestedClubId).isEqualTo("driver")
        viewModel.onConfirmDismissed()

        // With a shot taken, the same long distance to the green suggests another wood.
        update { it.copy(shots = listOf(com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, tee, 0L, 100))) }
        viewModel.onAddShot()
        assertThat(viewModel.uiState.value.confirm?.suggestedClubId).isEqualTo("3w")
    }

    @Test
    fun withRatingOffSaveAddsAGoodHitWithTheSelectedClub() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        appSettings.value = AppSettings(rateHits = false)
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onClubSelected("7i")
        // Picking a club only selects it. Save adds the shot.
        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
        assertThat(viewModel.uiState.value.confirm?.rateHits).isFalse()
        viewModel.onSaveShot()

        verify { session.addShot("7i", ShotRating.Good, tee, any()) }
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun cancelClosesTheSheetWithoutAddingTheShot() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        appSettings.value = AppSettings(rateHits = false)
        val viewModel = createViewModel()
        viewModel.onAddShot()
        viewModel.onClubSelected("7i")

        viewModel.onConfirmDismissed()

        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun addingAShotOpensTheClubSheetWithoutChangingTheRound() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()

        viewModel.onAddShot()

        assertThat(viewModel.uiState.value.confirm).isNotNull()
        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
    }

    @Test
    fun anAddedShotReachesTheRoundOnceTheClubAndRatingArePicked() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onClubSelected("7i")
        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
        viewModel.onShotRated(ShotRating.Good)

        verify { session.addShot("7i", ShotRating.Good, tee, any()) }
        assertThat(viewModel.uiState.value.confirm).isNull()
    }

    @Test
    fun closingTheSheetForAnAddedShotLeavesNothingBehind() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onConfirmDismissed()

        assertThat(viewModel.uiState.value.confirm).isNull()
        verify(exactly = 0) { session.addShot(any(), any(), any(), any()) }
    }

    @Test
    fun onTheGreenTheStepperStartsAtTheSuggestionAndStaysBetweenZeroAndNine() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        updateLive { HoleTracker.markOnGreen(it) }
        assertThat(viewModel.uiState.value.onGreen).isTrue()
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
        updateLive { HoleTracker.markOnGreen(it) }
        viewModel.onPuttsChanged(1)

        viewModel.onSaveHole()

        verify { session.finishHole(3, 0, 0) }
    }

    @Test
    fun penaltyStrokesAddedOnTheWatchShowOnTheMapAndStartTheStepper() = runTest(dispatcher) {
        startRound()
        update { RoundEngine.addPenaltyStrokes(it, 2) }
        updateLive { HoleTracker.markOnGreen(it) }
        val viewModel = createViewModel()

        assertThat(viewModel.uiState.value.penaltyStrokes).isEqualTo(2)
        assertThat(viewModel.uiState.value.penalties).isEqualTo(2)
        // They count in the score the panel shows: no shots, 2 putts, 2 penalty strokes.
        assertThat(viewModel.uiState.value.holeStrokes).isEqualTo(4)
    }

    @Test
    fun theStepperChangesThePenaltyStrokesWithinNoneAndTheMostAHoleTakes() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        viewModel.onPenaltiesChanged(-1)
        assertThat(viewModel.uiState.value.penalties).isEqualTo(0)
        repeat(12) { viewModel.onPenaltiesChanged(1) }
        assertThat(viewModel.uiState.value.penalties).isEqualTo(RoundEngine.MAX_PENALTY_STROKES)
    }

    @Test
    fun savingTheHoleScoresThePenaltyStrokesOnTheStepper() = runTest(dispatcher) {
        startRound()
        update { RoundEngine.addPenaltyStrokes(it, 1) }
        updateLive { HoleTracker.markOnGreen(it) }
        val viewModel = createViewModel()
        viewModel.onPenaltiesChanged(2)

        viewModel.onSaveHole()

        verify { session.finishHole(2, 0, 3) }
    }

    @Test
    fun theScoreIncludesTheConfirmedShots() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        updateLive { HoleTracker.confirmShot(HoleTracker.onSwingDetected(it, tee.copy(lon = tee.lon + 0.01), 1_000L), "driver", ShotRating.Good) }
        updateLive { HoleTracker.markOnGreen(it) }

        assertThat(viewModel.uiState.value.shotsOnHole).isEqualTo(1)
        assertThat(viewModel.uiState.value.holeStrokes).isEqualTo(3)
        assertThat(viewModel.uiState.value.strokeNumber).isEqualTo(2)
    }

    @Test
    fun puttsStartOverOnTheNextHole() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        updateLive { HoleTracker.markOnGreen(it) }
        viewModel.onPuttsChanged(3)

        updateLive { HoleTracker.finishHole(it, putts = 6) }

        // The suggestion is the round's average, and never more than 4.
        assertThat(viewModel.uiState.value.putts).isEqualTo(4)
    }

    @Test
    fun theLastShotGrowsAsThePlayerWalksToTheBall() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        updateLive { HoleTracker.confirmShot(HoleTracker.onSwingDetected(it, tee.copy(lon = tee.lon + 0.01), 1_000L), "driver", ShotRating.Good) }
        assertThat(viewModel.uiState.value.lastShotYards).isNull()

        updateLive { HoleTracker.onPosition(it, north(tee.copy(lon = tee.lon + 0.01), 200.0)) }

        assertThat(viewModel.uiState.value.lastShotYards).isEqualTo(219)
    }

    @Test
    fun aShotThatWentNowhereReportsNoDistance() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        // A shot added by hand where the player stands, then the player marks the green in the same spot.
        updateLive { HoleTracker.confirmShot(HoleTracker.onSwingDetected(it, tee.copy(lon = tee.lon + 0.01), 1_000L), "driver", ShotRating.Good) }
        updateLive { HoleTracker.onPosition(it, tee.copy(lon = tee.lon + 0.01)) }
        updateLive { HoleTracker.markOnGreen(it) }

        assertThat(viewModel.uiState.value.lastShotYards).isNull()
    }

    @Test
    fun thereIsNoHoleAfterTheLastOne() = runTest(dispatcher) {
        startRound(startingHole = 3)
        // Starting on 3 plays 3, 1, 2. Hole 2 is last.
        update { it.copy(holeIndex = 2) }
        val viewModel = createViewModel()

        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)
        assertThat(viewModel.uiState.value.canGoToNextHole).isFalse()
        viewModel.onNextHole()
        verify(exactly = 0) { session.goToHole(any()) }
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

    private fun simulate() { appSettings.value = AppSettings(simulateLocation = true) }

    @Test
    fun aNewRoundStartsTheVirtualPlayerOnTheFirstTee() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()

        assertThat(simulator.position.value).isEqualTo(course.holes[0].tee)
        assertThat(sentPositions).containsExactly(course.holes[0].tee)
        assertThat(viewModel.uiState.value.simulating).isTrue()
    }

    @Test
    fun aRoundWithShotsOnTheCurrentHoleStartsTheVirtualPlayerWhereTheLastShotWasHit() = runTest(dispatcher) {
        simulate()
        startRound()
        val firstShot = com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, course.holes[0].tee, 0L, 230)
        val lastShot = com.maphack.doublebogey.shared.round.Shot(1, 2, "7i", ShotRating.Good, north(tee, 230.0), 0L, 150)
        update { it.copy(shots = listOf(firstShot, lastShot)) }
        createViewModel()

        assertThat(simulator.position.value).isEqualTo(lastShot.from)
        assertThat(sentPositions).containsExactly(lastShot.from)
    }

    @Test
    fun aRoundStartedOnALaterHoleStartsOnThatTee() = runTest(dispatcher) {
        simulate()
        startRound(startingHole = 2)
        createViewModel()

        assertThat(simulator.position.value).isEqualTo(course.holes[1].tee)
    }

    @Test
    fun theVirtualPlayerIsPlacedOnlyOncePerRound() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        viewModel.onSimulateStep(SimulationDirection.Up)
        val moved = simulator.position.value
        sentPositions.clear()

        track { it.copy(position = moved) }

        assertThat(simulator.position.value).isEqualTo(moved)
        assertThat(sentPositions).isEmpty()
    }

    @Test
    fun aSecondRoundPlacesTheVirtualPlayerAgain() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        viewModel.onSimulateStep(SimulationDirection.Up)

        sessionState.value = SessionState(round = RoundEngine.start(course, 1, "r2", 0L))

        assertThat(simulator.position.value).isEqualTo(course.holes[0].tee)
    }

    @Test
    fun nothingIsSimulatedUnlessTheSettingIsOn() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        assertThat(viewModel.uiState.value.simulating).isFalse()
        assertThat(simulator.position.value).isNull()
        assertThat(sentPositions).isEmpty()
    }

    @Test
    fun theArrowsMoveThePlayerAcrossTheScreenOnBothDevices() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        val start = course.holes[0].tee
        sentPositions.clear()

        // The map has the green straight up, and the green is north of the tee.
        viewModel.onSimulateStep(SimulationDirection.Up)
        val up = simulator.position.value!!
        assertThat(up.lat).isGreaterThan(start.lat)
        assertThat(Geo.distanceMeters(start, up)).isWithin(0.1).of(1.0)

        viewModel.onSimulateStep(SimulationDirection.Right)
        assertThat(simulator.position.value!!.lon).isGreaterThan(up.lon)

        viewModel.onSimulateStep(SimulationDirection.Left)
        viewModel.onSimulateStep(SimulationDirection.Left)
        assertThat(simulator.position.value!!.lon).isLessThan(up.lon)

        viewModel.onSimulateStep(SimulationDirection.Down)
        assertThat(sentPositions).hasSize(5)
        assertThat(sentPositions.last()).isEqualTo(simulator.position.value)
    }

    @Test
    fun anArrowDoesNothingWithoutAPosition() = runTest(dispatcher) {
        startRound()
        createViewModel().onSimulateStep(SimulationDirection.Up)

        assertThat(simulator.position.value).isNull()
        assertThat(sentPositions).isEmpty()
    }

    @Test
    fun whileWalkingToTheNextTeeUpPointsAtIt() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        val before = simulator.position.value!!
        // Hole 1 is saved with the player at its tee. The round moves to hole 2, whose tee is far away.
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(before)), putts = 2) }

        viewModel.onSimulateStep(SimulationDirection.Up)

        // Hole 2 starts east of hole 1, so the way to its tee is east.
        assertThat(simulator.position.value!!.lon).isGreaterThan(before.lon)
        assertThat(simulator.position.value!!.lat).isWithin(0.000001).of(before.lat)
    }

    @Test
    fun theWalkToTheNextTeeCanBeTurnedOffAndDistancesCanBeInMeters() = runTest {
        appSettings.value = AppSettings(showWalkToTee = false, useMeters = true)
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }

        val state = createViewModel().uiState.value

        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.walkingToTee).isFalse()
        assertThat(state.unit).isEqualTo(DistanceUnit.Meters)
    }

    /** A cart path from the green of hole 1 south, then east to the tee of hole 2. */
    private fun withACartPathToTheNextTee(): LatLng {
        val green = course.holes[0].line.last()
        val corner = green.copy(lat = tee.lat)
        course = course.copy(paths = listOf(listOf(green, corner, course.holes[1].line.first())))
        return corner
    }

    @Test
    fun theWalkToTheNextTeeFollowsACartPathWhenTheCourseHasOne() = runTest(dispatcher) {
        val corner = withACartPathToTheNextTee()
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }

        val route = createViewModel().uiState.value.walkRoute

        assertThat(route).isNotNull()
        assertThat(route!!.points.any { Geo.distanceMeters(it, corner) < 1.0 }).isTrue()
        assertThat(route.points.last()).isEqualTo(course.holes[1].line.first())
    }

    @Test
    fun theWalkStaysStraightWhenTheSettingIsOffOrTheCourseHasNoPaths() = runTest(dispatcher) {
        withACartPathToTheNextTee()
        appSettings.value = AppSettings(walkOnPaths = false)
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }
        assertThat(createViewModel().uiState.value.walkRoute).isNull()

        appSettings.value = AppSettings()
        course = course.copy(paths = emptyList())
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }
        assertThat(createViewModel().uiState.value.walkRoute).isNull()
    }

    @Test
    fun savingAHoleStartsTheWalkToTheNextTee() = runTest(dispatcher) {
        startRound()
        // The player saves hole 1 from its green, a long way from the tee of hole 2.
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }

        val state = createViewModel().uiState.value

        // The screen is already on the next hole, with the way to its tee.
        assertThat(state.walkingToTee).isTrue()
        assertThat(state.holeRef).isEqualTo(2)
        assertThat(state.hole?.ref).isEqualTo(2)
        assertThat(state.currentHoleRef).isEqualTo(2)
        assertThat(state.isCurrentHole).isTrue()
    }

    @Test
    fun theWalkToTheNextTeeReportsTheWayThePlayerFaces() = runTest(dispatcher) {
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.headingDegrees).isNull()

        // A compass that reports true north is used as it is.
        headings.emit(CompassHeading(degrees = 123f, magnetic = false))

        assertThat(viewModel.uiState.value.walkingToTee).isTrue()
        assertThat(viewModel.uiState.value.headingDegrees).isEqualTo(123.0)
    }

    @Test
    fun whileWalkingTheNextHoleStartsWithNoShots() = runTest(dispatcher) {
        val shot = com.maphack.doublebogey.shared.round.Shot(1, 1, "7i", ShotRating.Good, course.holes[0].tee, 0L, 150)
        startRound()
        update { it.copy(shots = listOf(shot)) }
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }

        val state = createViewModel().uiState.value

        assertThat(state.walkingToTee).isTrue()
        assertThat(state.shotsOnHole).isEqualTo(0)
        assertThat(state.shots).isEmpty()
        assertThat(state.lastShotYards).isNull()
        assertThat(state.confirm).isNull()
    }

    @Test
    fun whileWalkingTheMapShowsTheNextHolesImage() = runTest(dispatcher) {
        val second = imagery()
        images[course.osmId to 2] = second
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it), putts = 2) }

        assertThat(createViewModel().uiState.value.imagery).isSameInstanceAs(second)
    }

    @Test
    fun gettingToTheTeeEndsTheWalkAndAWanderingFixDoesNotBringItBack() = runTest(dispatcher) {
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it.at(course.holes[0].line.last())), putts = 2) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.walkingToTee).isTrue()

        updateLive { HoleTracker.onPosition(it, course.holes[1].tee) }
        assertThat(viewModel.uiState.value.walkingToTee).isFalse()
        assertThat(viewModel.uiState.value.holeRef).isEqualTo(2)

        // GPS wanders 40 m off. The player has been at the tee, so the way to it doesn't come back.
        updateLive { HoleTracker.onPosition(it, north(course.holes[1].tee, 40.0)) }
        assertThat(viewModel.uiState.value.walkingToTee).isFalse()
    }

    @Test
    fun theImageOfTheWholeCourseIsLoadedForTheMap() = runTest(dispatcher) {
        val whole = imagery()
        overviewImage = whole
        startRound()

        assertThat(createViewModel().uiState.value.backdrop).isSameInstanceAs(whole)
    }

    @Test
    fun thePlayerIsNotWalkingBeforeTheHoleIsSaved() = runTest(dispatcher) {
        startRound()

        assertThat(createViewModel().uiState.value.walkingToTee).isFalse()
    }

    @Test
    fun movingToTheNextHoleDoesNotMoveAVirtualPlayer() = runTest(dispatcher) {
        simulate()
        startRound()
        updateLive { HoleTracker.finishHole(HoleTracker.markOnGreen(it), putts = 2) }
        val viewModel = createViewModel()
        val where = simulator.position.value
        sentPositions.clear()

        update { it }

        assertThat(simulator.position.value).isEqualTo(where)
        assertThat(sentPositions).isEmpty()
        assertThat(viewModel.uiState.value.walkingToTee).isFalse()
    }

    @Test
    fun aLongerStepMovesThePlayerFarther() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        val start = course.holes[0].tee

        viewModel.onSimulateStep(SimulationDirection.Up, meters = 5.0)

        assertThat(Geo.distanceMeters(start, simulator.position.value!!)).isWithin(0.1).of(5.0)
    }

    @Test
    fun withRatingOnPickingAClubMovesToTheRatingStep() = runTest(dispatcher) {
        startRound()
        track { it.copy(position = tee) }
        val viewModel = createViewModel()
        viewModel.onAddShot()

        viewModel.onClubSelected("7i")

        assertThat(viewModel.uiState.value.confirm?.step).isEqualTo(ConfirmStep.Rating)
    }

    @Test
    fun theWatchIsHiddenWhenItIsTurnedOffInSettings() = runTest(dispatcher) {
        startRound()
        appSettings.value = AppSettings(watchEnabled = false)

        assertThat(createViewModel().uiState.value.watchEnabled).isFalse()
    }

    @Test
    fun shotsOnTheHoleAreMarkedWhereTheyWereHitWithTheirClub() = runTest(dispatcher) {
        startRound()
        val driver = com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, course.holes[0].tee, 0L, 240)
        update { it.copy(shots = listOf(driver)) }

        val shots = createViewModel().uiState.value.shots

        assertThat(shots).containsExactly(ShotOnMap(course.holes[0].tee, "Dr", strokeNumber = 1, yards = 240, rating = com.maphack.doublebogey.shared.round.ShotRating.Good))
    }

    @Test
    fun tappingAShotSelectsItAndDeletingTakesItAway() = runTest(dispatcher) {
        startRound()
        val driver = com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, course.holes[0].tee, 0L, 240)
        update { it.copy(shots = listOf(driver)) }
        val viewModel = createViewModel()

        viewModel.onShotTapped(viewModel.uiState.value.shots.single())
        assertThat(viewModel.uiState.value.selectedShot?.strokeNumber).isEqualTo(1)

        viewModel.onDeleteSelectedShot()
        verify { session.deleteShot(1) }
        assertThat(viewModel.uiState.value.selectedShot).isNull()
    }

    @Test
    fun tappingTheSelectedShotAgainLetsGoOfIt() = runTest(dispatcher) {
        startRound()
        update { it.copy(shots = listOf(com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, course.holes[0].tee, 0L, 240))) }
        val viewModel = createViewModel()
        val shot = viewModel.uiState.value.shots.single()

        viewModel.onShotTapped(shot)
        viewModel.onShotTapped(shot)

        assertThat(viewModel.uiState.value.selectedShot).isNull()
    }

    @Test
    fun aShotOnAnotherHoleCantBeSelected() = runTest(dispatcher) {
        startRound()
        val shot = com.maphack.doublebogey.shared.round.Shot(1, 1, "7i", ShotRating.Good, course.holes[0].tee, 0L, 150)
        update { it.copy(holeIndex = 1, completedHoles = listOf(com.maphack.doublebogey.shared.round.HoleScore(1, listOf(shot), putts = 2))) }
        val viewModel = createViewModel()
        viewModel.onPreviousHole()

        viewModel.onShotTapped(viewModel.uiState.value.shots.single())

        assertThat(viewModel.uiState.value.selectedShot).isNull()
    }

    @Test
    fun theBallButtonShowsNearTheGreenAfterAShotAndAsksTheRoundToMarkIt() = runTest(dispatcher) {
        startRound()
        val green = course.holes[0].line.last()
        update { it.copy(shots = listOf(com.maphack.doublebogey.shared.round.Shot(1, 1, "driver", ShotRating.Good, course.holes[0].tee, 0L))) }
        track { it.copy(position = north(green, -20.0)) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.canMarkBall).isTrue()

        viewModel.onBallHere()
        verify { session.markBallHere() }

        track { it.copy(position = north(green, -200.0)) }
        assertThat(viewModel.uiState.value.canMarkBall).isFalse()
        track { it.copy(position = north(green, -20.0), ballAt = north(green, -20.0)) }
        assertThat(viewModel.uiState.value.canMarkBall).isFalse()
    }

    @Test
    fun theDistancesAreLeftOffWithinTenYardsOfTheGreen() = runTest(dispatcher) {
        startRound()
        val green = course.holes[0].line.last()
        track { it.copy(position = north(green, -30.0)) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.closeToGreen).isFalse()

        track { it.copy(position = north(green, -6.0)) }
        assertThat(viewModel.uiState.value.closeToGreen).isTrue()
    }

    @Test
    fun aHoleThatWasPlayedShowsItsShotsWhenYouLookAtIt() = runTest(dispatcher) {
        val round = startRound()
        val shot = com.maphack.doublebogey.shared.round.Shot(1, 1, "7i", ShotRating.Good, course.holes[0].tee, 0L, 150)
        update { it.copy(holeIndex = 1, completedHoles = listOf(com.maphack.doublebogey.shared.round.HoleScore(1, listOf(shot), putts = 2))) }
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.shots).isEmpty()

        viewModel.onPreviousHole()

        assertThat(viewModel.uiState.value.shots.map { it.club }).containsExactly("7i")
    }

    @Test
    fun aTappedSpotIsKeptForThatHoleOnly() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 1) }
        val viewModel = createViewModel()
        val spot = north(course.holes[1].tee, 100.0)

        viewModel.onTargetChanged(spot)
        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(spot)

        viewModel.onPreviousHole()
        assertThat(viewModel.uiState.value.measureTarget).isNull()

        viewModel.onNextHole()
        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(spot)
    }
    @Test
    fun tappingTheTargetAgainTakesItAway() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        viewModel.onTargetChanged(north(course.holes[0].tee, 100.0))

        viewModel.onTargetChanged(null)

        assertThat(viewModel.uiState.value.measureTarget).isNull()
    }

    private fun twoShotsOnTheGreen() {
        startRound()
        val shots = (1..2).map {
            com.maphack.doublebogey.shared.round.Shot(1, it, "7i", ShotRating.Good, course.holes[0].tee, 0L, 150)
        }
        updateLive { HoleTracker.markOnGreen(it.copy(round = it.round.copy(shots = shots))) }
    }

    @Test
    fun theShotsStepperStartsAtTheShotsTheWatchRecorded() = runTest(dispatcher) {
        twoShotsOnTheGreen()

        val state = createViewModel().uiState.value

        assertThat(state.shotsToGreen).isEqualTo(2)
        assertThat(state.holeStrokes).isEqualTo(2 + state.putts)
    }

    @Test
    fun addingAShotCountsAsAStrokeAndIsSavedWithTheHole() = runTest(dispatcher) {
        twoShotsOnTheGreen()
        val viewModel = createViewModel()

        viewModel.onShotsChanged(1)
        val state = viewModel.uiState.value
        viewModel.onSaveHole()

        assertThat(state.shotsToGreen).isEqualTo(3)
        assertThat(state.holeStrokes).isEqualTo(3 + state.putts)
        verify { session.finishHole(state.putts, 1, 0) }
    }

    @Test
    fun theShotsCantGoBelowZero() = runTest(dispatcher) {
        twoShotsOnTheGreen()
        val viewModel = createViewModel()

        repeat(5) { viewModel.onShotsChanged(-1) }

        assertThat(viewModel.uiState.value.shotsToGreen).isEqualTo(0)
    }

    @Test
    fun theShotChangesStartOverOnTheNextHole() = runTest(dispatcher) {
        twoShotsOnTheGreen()
        val viewModel = createViewModel()
        viewModel.onShotsChanged(2)

        updateLive { HoleTracker.finishHole(it, putts = 2, strokeAdjustment = 2) }

        assertThat(viewModel.uiState.value.strokeAdjustment).isEqualTo(0)
    }

    @Test
    fun theSavePanelCanBeHiddenAndBroughtBack() = runTest(dispatcher) {
        twoShotsOnTheGreen()
        val viewModel = createViewModel()
        // Reaching the green doesn't open the panel by itself.
        assertThat(viewModel.uiState.value.greenPanelHidden).isTrue()

        viewModel.onGreenPanelShown()
        assertThat(viewModel.uiState.value.greenPanelHidden).isFalse()

        viewModel.onGreenPanelHidden()
        assertThat(viewModel.uiState.value.greenPanelHidden).isTrue()
    }

    @Test
    fun theSavePanelStaysClosedWhenThePlayerReachesTheNextGreen() = runTest(dispatcher) {
        twoShotsOnTheGreen()
        val viewModel = createViewModel()
        viewModel.onGreenPanelShown()

        // The hole is saved and the next one starts, then the player gets to its green.
        updateLive { HoleTracker.finishHole(it, putts = 2) }
        updateLive { HoleTracker.markOnGreen(it) }

        assertThat(viewModel.uiState.value.onGreen).isTrue()
        assertThat(viewModel.uiState.value.greenPanelHidden).isTrue()
    }

    @Test
    fun nearTheGreenUpOnTheArrowsIsTheHolesDirectionNotTheWayToTheGreen() = runTest(dispatcher) {
        simulate()
        startRound()
        val viewModel = createViewModel()
        // 30 m east of the green of hole 1, which lies 300 m north of its tee.
        val green = course.holes[0].line.last()
        val beside = LatLng(green.lat, green.lon + 30.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(green.lat))))
        simulator.moveTo(beside)

        viewModel.onSimulateStep(SimulationDirection.Up)

        // The map is held to the hole's direction, so up is north. It isn't west, toward the green.
        val moved = simulator.position.value!!
        assertThat(moved.lat).isGreaterThan(beside.lat)
        assertThat(moved.lon).isWithin(0.000001).of(beside.lon)
    }

    @Test
    fun aTapFarFromTheHoleIsIgnored() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        val near = north(course.holes[0].tee, 100.0)
        viewModel.onTargetChanged(near)

        // 400 m east of the hole is nowhere near it.
        val faraway = LatLng(near.lat, near.lon + 0.005)
        viewModel.onTargetChanged(faraway)

        // The tap does nothing, and the target already there stays.
        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(near)
    }

    @Test
    fun aFarTapDoesNotStartAMeasurementEither() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        viewModel.onTargetChanged(LatLng(course.holes[0].tee.lat, course.holes[0].tee.lon + 0.005))

        assertThat(viewModel.uiState.value.measureTarget).isNull()
    }

    @Test
    fun aTapJustBesideTheLineOfPlayIsStillMeasured() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        val tee = course.holes[0].tee
        // About 15 m to the side of the line of play.
        val beside = LatLng(tee.lat + 150.0 / 111_195.0, tee.lon + 15.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(tee.lat))))

        viewModel.onTargetChanged(beside)

        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(beside)
    }

    @Test
    fun aTapWellOutsideTheGroundOfTheHoleIsIgnoredEvenIfItIsOnTheMap() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        val tee = course.holes[0].tee
        // About 50 m to the side of the line of play, in the rough, with no fairway or hazard there.
        val farSide = LatLng(tee.lat + 150.0 / 111_195.0, tee.lon + 50.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(tee.lat))))

        viewModel.onTargetChanged(farSide)

        assertThat(viewModel.uiState.value.measureTarget).isNull()
    }

    @Test
    fun takingTheTargetAwayStillWorks() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()
        viewModel.onTargetChanged(north(course.holes[0].tee, 100.0))

        viewModel.onTargetChanged(null)

        assertThat(viewModel.uiState.value.measureTarget).isNull()
    }

    private fun playerHalfwayUpHole1() {
        startRound()
        track { it.copy(position = north(course.holes[0].tee, 150.0)) }
    }

    @Test
    fun aTapWellBehindThePlayerIsIgnored() = runTest(dispatcher) {
        playerHalfwayUpHole1()
        val viewModel = createViewModel()

        // 60 m back toward the tee, past the 30 m the player can reach behind.
        viewModel.onTargetChanged(north(course.holes[0].tee, 90.0))

        assertThat(viewModel.uiState.value.measureTarget).isNull()
    }

    @Test
    fun aTapJustBehindThePlayerStillMeasures() = runTest(dispatcher) {
        playerHalfwayUpHole1()
        val viewModel = createViewModel()
        val justBehind = north(course.holes[0].tee, 130.0)

        viewModel.onTargetChanged(justBehind)

        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(justBehind)
    }

    @Test
    fun aTapAheadOfThePlayerMeasuresAndABehindTapDoesNotMoveIt() = runTest(dispatcher) {
        playerHalfwayUpHole1()
        val viewModel = createViewModel()
        val ahead = north(course.holes[0].tee, 220.0)
        viewModel.onTargetChanged(ahead)

        viewModel.onTargetChanged(north(course.holes[0].tee, 40.0))

        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(ahead)
    }

    @Test
    fun aTapToTheSideOfThePlayerMeasuresWhateverTheDistanceAlongTheHole() = runTest(dispatcher) {
        playerHalfwayUpHole1()
        val viewModel = createViewModel()
        val tee = course.holes[0].tee
        // Level with the player, 15 m to the east.
        val beside = LatLng(tee.lat + 150.0 / 111_195.0, tee.lon + 15.0 / (111_195.0 * kotlin.math.cos(Math.toRadians(tee.lat))))

        viewModel.onTargetChanged(beside)

        assertThat(viewModel.uiState.value.measureTarget).isEqualTo(beside)
    }

    @Test
    fun nextOnTheHoleBeingPlayedMovesTheRoundToTheNextHole() = runTest(dispatcher) {
        startRound()
        val viewModel = createViewModel()

        viewModel.onNextHole()

        verify { session.goToHole(2) }
    }

    private fun onHole2WithHole1Scored(shots: Int = 1, putts: Int = 2) {
        startRound()
        val recorded = (1..shots).map { com.maphack.doublebogey.shared.round.Shot(1, it, "7i", ShotRating.Good, course.holes[0].tee, 0L, 150) }
        update { it.copy(holeIndex = 1, completedHoles = listOf(com.maphack.doublebogey.shared.round.HoleScore(1, recorded, putts))) }
    }

    @Test
    fun anEarlierHoleShowsItsSavedScoreToFix() = runTest(dispatcher) {
        onHole2WithHole1Scored(shots = 2, putts = 2)
        val viewModel = createViewModel()
        assertThat(viewModel.uiState.value.editingPastHole).isFalse()

        viewModel.onPreviousHole()

        val state = viewModel.uiState.value
        assertThat(state.editingPastHole).isTrue()
        assertThat(state.shotsToGreen).isEqualTo(2)
        assertThat(state.putts).isEqualTo(2)
        assertThat(state.holeStrokes).isEqualTo(4)
    }

    @Test
    fun aSkippedHoleStartsWithNoShotsAndTheSuggestedPutts() = runTest(dispatcher) {
        startRound()
        update { it.copy(holeIndex = 1) }
        val viewModel = createViewModel()

        viewModel.onPreviousHole()

        assertThat(viewModel.uiState.value.editingPastHole).isTrue()
        assertThat(viewModel.uiState.value.shotsToGreen).isEqualTo(0)
        assertThat(viewModel.uiState.value.putts).isEqualTo(2)
    }

    @Test
    fun theSteppersChangeTheEarlierHolesScoreAndSaveSendsIt() = runTest(dispatcher) {
        onHole2WithHole1Scored(shots = 1, putts = 2)
        val viewModel = createViewModel()
        viewModel.onPreviousHole()

        viewModel.onShotsChanged(2)
        viewModel.onPuttsChanged(1)
        assertThat(viewModel.uiState.value.shotsToGreen).isEqualTo(3)
        assertThat(viewModel.uiState.value.putts).isEqualTo(3)
        assertThat(viewModel.uiState.value.holeStrokes).isEqualTo(6)

        viewModel.onSaveHole()

        verify { session.editHoleScore(1, 3, 3, 0) }
        verify(exactly = 0) { session.finishHole(any(), any(), any()) }
        // Saving goes back to the hole being played.
        assertThat(viewModel.uiState.value.isCurrentHole).isTrue()
        assertThat(viewModel.uiState.value.editingPastHole).isFalse()
    }

    @Test
    fun fixingAnEarlierHoleDoesNotChangeTheCountersForTheHoleBeingPlayed() = runTest(dispatcher) {
        onHole2WithHole1Scored()
        val viewModel = createViewModel()
        viewModel.onPuttsChanged(1)
        val playingPutts = viewModel.uiState.value.putts

        viewModel.onPreviousHole()
        viewModel.onPuttsChanged(-1)
        viewModel.onBackToCurrentHole()

        assertThat(viewModel.uiState.value.putts).isEqualTo(playingPutts)
    }

    @Test
    fun theShotsOfAnEarlierHoleCantGoBelowZero() = runTest(dispatcher) {
        onHole2WithHole1Scored(shots = 1)
        val viewModel = createViewModel()
        viewModel.onPreviousHole()

        repeat(4) { viewModel.onShotsChanged(-1) }

        assertThat(viewModel.uiState.value.shotsToGreen).isEqualTo(0)
    }
}
