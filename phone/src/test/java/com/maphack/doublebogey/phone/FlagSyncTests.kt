package com.maphack.doublebogey.phone

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.data.flags.FlagConfigRepository
import com.maphack.doublebogey.phone.data.flags.FlagSync
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.phone.data.settings.AppSettingsRepository
import com.maphack.doublebogey.phone.sync.WatchSync
import com.maphack.doublebogey.shared.flags.FeatureFlags
import com.maphack.doublebogey.shared.flags.Flag
import com.maphack.doublebogey.shared.flags.FlagConfig
import com.maphack.doublebogey.shared.flags.FlagRule
import com.maphack.doublebogey.shared.flags.FlagRules
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlagSyncTests {
    @org.junit.Before
    fun setMain() = kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.test.UnconfinedTestDispatcher())

    @org.junit.After
    fun resetMain() = kotlinx.coroutines.Dispatchers.resetMain()

    private val flag = Flag("club-wizard")

    private class FakeConfig(var refreshes: Int = 0, var failing: Boolean = false) : FlagConfigRepository {
        val flow = MutableStateFlow(FlagConfig("install-1"))
        override val config = flow
        override suspend fun refresh() {
            refreshes++
            if (failing) throw java.io.IOException("offline")
            flow.value = flow.value.copy(rules = FlagRules(mapOf("club-wizard" to FlagRule(enabled = true))))
        }
    }

    private val settings = object : AppSettingsRepository {
        override val settings = flowOf(AppSettings())
        override suspend fun save(settings: AppSettings) = Unit
    }

    @Test
    fun fetchesTheRulesAppliesThemAndSendsThemToTheWatch() = runTest {
        val config = FakeConfig()
        val flags = FeatureFlags()
        val watch = mockk<WatchSync>(relaxed = true)
        FlagSync(config, flags, watch, settings, backgroundScope).start()
        runCurrent()

        assertThat(config.refreshes).isEqualTo(1)
        assertThat(flags.isEnabled(flag)).isTrue()
        coVerify { watch.sendSettings(any()) }
    }

    @Test
    fun triesAgainSoonerAfterAFailureAndKeepsWhatItHad() = runTest {
        val config = FakeConfig(failing = true)
        FlagSync(config, FeatureFlags(), mockk(relaxed = true), settings, backgroundScope).start()
        runCurrent()
        assertThat(config.refreshes).isEqualTo(1)

        advanceTimeBy(61_000)
        assertThat(config.refreshes).isEqualTo(2)

        config.failing = false
        advanceTimeBy(61_000)
        assertThat(config.refreshes).isEqualTo(3)
        advanceTimeBy(29 * 60_000L)
        assertThat(config.refreshes).isEqualTo(3)
        advanceTimeBy(2 * 60_000L)
        assertThat(config.refreshes).isEqualTo(4)
    }

    @Test
    fun asksForAnUpdateOnlyWhenTheServerSaysThisVersionIsTooOld() = runTest {
        val config = FakeConfig()
        val viewModel = com.maphack.doublebogey.phone.AppViewModel(mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), config)
        // Tests run as version code 1.
        assertThat(viewModel.updateRequired.value).isNull()
        config.flow.value = FlagConfig("install-1", FlagRules(minPhoneVersionCode = 1))
        assertThat(viewModel.updateRequired.value).isNull()
        config.flow.value = FlagConfig("install-1", FlagRules(minPhoneVersionCode = 2, updateMessage = "Please update."))
        assertThat(viewModel.updateRequired.value?.message).isEqualTo("Please update.")
        config.flow.value = FlagConfig("install-1", FlagRules(minWatchVersionCode = 99))
        assertThat(viewModel.updateRequired.value).isNull()
    }

    @Test
    fun startingTwiceDoesNotDoubleTheWork() = runTest {
        val config = FakeConfig()
        val sync = FlagSync(config, FeatureFlags(), mockk(relaxed = true), settings, backgroundScope)
        sync.start()
        sync.start()
        runCurrent()
        assertThat(config.refreshes).isEqualTo(1)
    }
}
