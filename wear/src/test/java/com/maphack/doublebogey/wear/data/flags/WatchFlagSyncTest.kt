package com.maphack.doublebogey.wear.data.flags

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.shared.flags.FeatureFlags
import com.maphack.doublebogey.shared.flags.Flag
import com.maphack.doublebogey.shared.flags.FlagConfig
import com.maphack.doublebogey.shared.flags.FlagRule
import com.maphack.doublebogey.shared.flags.FlagRules
import com.maphack.doublebogey.shared.settings.WatchSettings
import com.maphack.doublebogey.wear.data.settings.WatchSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchFlagSyncTest {
    private class FakeSettings : WatchSettingsRepository {
        val flow = MutableStateFlow(WatchSettings())
        override val settings = flow
        override suspend fun save(settings: WatchSettings) { flow.value = settings }
    }

    private val flag = Flag("club-wizard")

    private fun rules(percent: Int) = FlagConfig("install-1", FlagRules(mapOf("club-wizard" to FlagRule(enabled = true, rolloutPercent = percent))))

    @Test
    fun followsTheRulesThePhoneSends() = runTest {
        val settings = FakeSettings()
        val flags = FeatureFlags()
        WatchFlagSync(settings, flags, backgroundScope).start()
        runCurrent()
        assertThat(flags.isEnabled(flag)).isFalse()

        settings.save(WatchSettings(flags = rules(100)))
        runCurrent()
        assertThat(flags.isEnabled(flag)).isTrue()

        settings.save(WatchSettings(flags = rules(0)))
        runCurrent()
        assertThat(flags.isEnabled(flag)).isFalse()
    }

    @Test
    fun otherSettingChangesDoNotRedrawTheFlags() = runTest {
        val settings = FakeSettings()
        val flags = FeatureFlags()
        WatchFlagSync(settings, flags, backgroundScope).start()
        runCurrent()
        val revision = flags.revision.value
        settings.save(WatchSettings(useMeters = true))
        runCurrent()
        assertThat(flags.revision.value).isEqualTo(revision)
    }
}
