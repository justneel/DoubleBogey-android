package com.justneel.golfrangefinder.phone.bag

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.justneel.golfrangefinder.phone.data.bag.ClubBagRepository
import com.justneel.golfrangefinder.phone.data.round.RoundRepository
import com.justneel.golfrangefinder.phone.data.settings.AppSettings
import com.justneel.golfrangefinder.phone.data.settings.AppSettingsRepository
import com.justneel.golfrangefinder.phone.sync.WatchSync
import com.justneel.golfrangefinder.shared.club.ClubBag
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.shared.round.SwingFilter
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Setting up a club's swings, and looking at its statistics one swing at a time. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClubDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val bag = MutableStateFlow(ClubBag.Default)
    private val watchSync = mockk<WatchSync>(relaxed = true)

    private fun shot(n: Int, swing: String?, yards: Int) =
        Shot(1, n, "pw", ShotRating.Good, LatLng(0.0, 0.0), n * 1_000L, distanceYards = yards, swingId = swing)

    private val rounds = listOf(
        Round("r1", 1L, "Test", 0L, holes = listOf(HoleScore(1, listOf(shot(1, null, 120), shot(2, "half-swing", 80), shot(3, "half-swing", 90)), putts = 2))),
    )

    private fun viewModel() = ClubDetailViewModel(
        savedStateHandle = SavedStateHandle(mapOf<String, Any>("clubId" to "pw")),
        editor = BagEditor(
            object : ClubBagRepository {
                override val bag: Flow<ClubBag> = this@ClubDetailViewModelTest.bag
                override suspend fun save(bag: ClubBag) { this@ClubDetailViewModelTest.bag.value = bag }
            },
            watchSync,
        ),
        clubBagRepository = object : ClubBagRepository {
            override val bag: Flow<ClubBag> = this@ClubDetailViewModelTest.bag
            override suspend fun save(bag: ClubBag) = Unit
        },
        appSettings = object : AppSettingsRepository {
            override val settings: Flow<AppSettings> = MutableStateFlow(AppSettings())
            override suspend fun save(settings: AppSettings) = Unit
        },
        roundRepository = object : RoundRepository {
            override suspend fun save(round: Round) = Unit
            override suspend fun get(id: String) = rounds.firstOrNull { it.id == id }
            override suspend fun all() = rounds
            override suspend fun delete(id: String) = Unit
        },
    )

    /** The state only updates while something collects it, as the screen does. */
    private fun kotlinx.coroutines.test.TestScope.collecting(viewModel: ClubDetailViewModel) = viewModel.also {
        backgroundScope.launch(dispatcher) { it.uiState.collect {} }
    }

    private val clubSwings get() = bag.value.find("pw")!!.swings

    @Test
    fun addingSwingsGivesTheClubSwingsAndSendsTheBagToTheWatch() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())

        viewModel.addSwing("Half swing", 80)
        viewModel.addSwing("Mini swing", 40)

        assertThat(clubSwings.map { it.name }).containsExactly("Half swing", "Mini swing").inOrder()
        assertThat(clubSwings.map { it.carryYards }).containsExactly(80, 40).inOrder()
        assertThat(viewModel.uiState.value.club?.swings).hasSize(2)
        coVerify(atLeast = 2) { watchSync.sendBag(any()) }
        // The other clubs are as they were.
        assertThat(bag.value.find("7i")!!.swings).isEmpty()
    }

    @Test
    fun aBlankNameAddsNothingAndTheDistanceStaysInRange() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())

        viewModel.addSwing("   ", 80)
        assertThat(clubSwings).isEmpty()

        viewModel.addSwing("Chip", 1)
        assertThat(clubSwings.single().carryYards).isEqualTo(5)
        viewModel.adjustSwingCarry("chip", 5)
        assertThat(clubSwings.single().carryYards).isEqualTo(10)
        viewModel.adjustSwingCarry("chip", -50)
        assertThat(clubSwings.single().carryYards).isEqualTo(5)
    }

    @Test
    fun resettingTheTypicalDistanceRestoresTheCatalogEstimateAndShotsHideIt() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())
        val default = bag.value.find("pw")!!.typicalCarryYards
        viewModel.adjustCarry(30)
        assertThat(bag.value.find("pw")!!.typicalCarryYards).isEqualTo(default + 30)

        viewModel.resetCarry()

        assertThat(bag.value.find("pw")!!.typicalCarryYards).isEqualTo(default)
        assertThat(viewModel.uiState.value.hasShots).isTrue()
    }

    @Test
    fun removingASwingTakesOnlyThatOneOut() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())
        viewModel.addSwing("Half swing", 80)
        viewModel.addSwing("Mini swing", 40)

        viewModel.removeSwing("half-swing")

        assertThat(clubSwings.map { it.id }).containsExactly("mini-swing")
    }

    @Test
    fun theStatisticsCanBeForAllShotsTheFullSwingOrOneSwing() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())
        viewModel.addSwing("Half swing", 80)
        assertThat(viewModel.uiState.value.report?.shotCount).isEqualTo(3)

        viewModel.onSwingFilterChanged(SwingFilter.Full)
        assertThat(viewModel.uiState.value.report?.shotCount).isEqualTo(1)

        viewModel.onSwingFilterChanged(SwingFilter.Only("half-swing"))
        val half = viewModel.uiState.value.report!!
        assertThat(half.shotCount).isEqualTo(2)
        assertThat(half.averageYards).isEqualTo(85)
    }

    @Test
    fun lookingAtASwingThatWasRemovedGoesBackToAllShots() = runTest(dispatcher) {
        val viewModel = collecting(viewModel())
        viewModel.addSwing("Half swing", 80)
        viewModel.onSwingFilterChanged(SwingFilter.Only("half-swing"))

        viewModel.removeSwing("half-swing")

        assertThat(viewModel.uiState.value.swingFilter).isEqualTo(SwingFilter.All)
        assertThat(viewModel.uiState.value.report?.shotCount).isEqualTo(3)
    }
}
