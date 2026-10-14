package com.justneel.golfrangefinder.wear

import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.model.Course
import com.justneel.golfrangefinder.shared.model.Hole
import com.justneel.golfrangefinder.shared.round.RoundEngine
import com.justneel.golfrangefinder.wear.round.session.RoundSession
import com.justneel.golfrangefinder.wear.round.session.SessionState
import com.justneel.golfrangefinder.wear.sync.WatchDataIngester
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
    private val settings = object : com.justneel.golfrangefinder.wear.data.settings.WatchSettingsRepository {
        override val settings = MutableStateFlow(com.justneel.golfrangefinder.shared.settings.WatchSettings())
        override suspend fun save(settings: com.justneel.golfrangefinder.shared.settings.WatchSettings) = Unit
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
    fun theAppTellsTheSessionWhenItIsOnScreen() = runTest(dispatcher) {
        AppViewModel(session, ingester, settings).onAppVisible()

        io.mockk.verify { session.ensureTracking() }
    }

    @Test
    fun followsThePhonesExerciseSetting() = runTest(dispatcher) {
        val viewModel = AppViewModel(session, ingester, settings)
        backgroundScope.launch { viewModel.recordExercise.collect { } }
        assertThat(viewModel.recordExercise.value).isFalse()

        settings.settings.value = com.justneel.golfrangefinder.shared.settings.WatchSettings(recordExercise = true)

        assertThat(viewModel.recordExercise.value).isTrue()
    }
}
