package com.maphack.doublebogey.wear

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.shared.geo.LatLng
import com.maphack.doublebogey.shared.model.Course
import com.maphack.doublebogey.shared.model.Hole
import com.maphack.doublebogey.shared.round.RoundEngine
import com.maphack.doublebogey.wear.round.session.RoundSession
import com.maphack.doublebogey.wear.round.session.SessionState
import com.maphack.doublebogey.wear.sync.WatchDataIngester
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What the watch app does when it opens. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val state = MutableStateFlow(SessionState())
    private val session = mockk<RoundSession>(relaxed = true).also { every { it.state } returns state }
    private val ingester = mockk<WatchDataIngester>(relaxed = true)
    private val settings = object : com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository {
        override val settings = MutableStateFlow(com.maphack.doublebogey.shared.settings.WatchSettings())
        override suspend fun save(settings: com.maphack.doublebogey.shared.settings.WatchSettings) = Unit
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aSavedRoundComesBackBeforeWhatThePhoneSentIsTakenIn() = runTest(dispatcher) {
        AppViewModel(session, ingester, settings)

        // The phone's copy may say the round has ended. It has to meet the saved round, so the round isn't started again.
        coVerifyOrder {
            session.resume()
            ingester.ingestExisting()
        }
    }

    @Test
    fun saysWhenARoundIsUnderWay() = runTest(dispatcher) {
        val viewModel = AppViewModel(session, ingester, settings)
        backgroundScope.launch { viewModel.hasRound.collect { } }
        assertThat(viewModel.hasRound.value).isFalse()

        val tee = LatLng(37.98, -122.06)
        val course = Course(1L, "Test", listOf(Hole(1, listOf(tee, LatLng(37.981, -122.06)))))
        state.value = SessionState(round = RoundEngine.start(course, 1, "r1", 0L))

        assertThat(viewModel.hasRound.value).isTrue()
    }

    @Test
    fun isNotReadyUntilTheAppHasLookedForARound() = runTest(dispatcher) {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        io.mockk.coEvery { ingester.ingestExisting() } coAnswers { gate.await() }
        val viewModel = AppViewModel(session, ingester, settings)
        assertThat(viewModel.ready.value).isFalse()

        gate.complete(Unit)

        assertThat(viewModel.ready.value).isTrue()
    }

    @Test
    fun isReadyAfterAWhileEvenIfTheDataLayerIsSlow() = runTest(dispatcher) {
        io.mockk.coEvery { ingester.ingestExisting() } coAnswers { kotlinx.coroutines.awaitCancellation() }
        val viewModel = AppViewModel(session, ingester, settings)
        assertThat(viewModel.ready.value).isFalse()

        testScheduler.advanceTimeBy(3_100)

        assertThat(viewModel.ready.value).isTrue()
    }

    @Test
    fun startsWithTheRoundAlreadyInTheSession() = runTest(dispatcher) {
        val tee = LatLng(37.98, -122.06)
        val course = Course(1L, "Test", listOf(Hole(1, listOf(tee, LatLng(37.981, -122.06)))))
        state.value = SessionState(round = RoundEngine.start(course, 1, "r1", 0L))

        assertThat(AppViewModel(session, ingester, settings).hasRound.value).isTrue()
    }

    @Test
    fun theAppTellsTheSessionWhenItIsOnScreen() = runTest(dispatcher) {
        AppViewModel(session, ingester, settings).onAppVisible()

        io.mockk.verify { session.ensureTracking() }
    }

    @Test
    fun followsThePhonesExerciseSetting() = runTest(dispatcher) {
        val viewModel = AppViewModel(session, ingester, settings)
        backgroundScope.launch { viewModel.recordExercise.collect { } }
        assertThat(viewModel.recordExercise.value).isFalse()

        settings.settings.value = com.maphack.doublebogey.shared.settings.WatchSettings(recordExercise = true)

        assertThat(viewModel.recordExercise.value).isTrue()
    }
}
