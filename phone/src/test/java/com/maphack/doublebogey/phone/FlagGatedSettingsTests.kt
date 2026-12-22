package com.maphack.doublebogey.phone

import com.google.common.truth.Truth.assertThat
import com.maphack.doublebogey.phone.data.settings.AppSettings
import com.maphack.doublebogey.shared.flags.FeatureFlags
import com.maphack.doublebogey.shared.flags.FlagConfig
import com.maphack.doublebogey.shared.flags.FlagRule
import com.maphack.doublebogey.shared.flags.FlagRules
import com.maphack.doublebogey.shared.flags.Flags
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FlagGatedSettingsTests {
    @Test
    fun theFlagsShipOnSoAnUnreachableServerChangesNothing() {
        val flags = FeatureFlags()
        assertThat(flags.isEnabled(Flags.EsriImagery)).isTrue()
        assertThat(flags.isEnabled(Flags.PlaysLike)).isTrue()
    }

    @Test
    fun theServerCanTurnEitherOff() = runTest {
        val flags = FeatureFlags()
        flags.update(
            FlagConfig("install-1", FlagRules(mapOf("esri-imagery" to FlagRule(enabled = false), "plays-like" to FlagRule(enabled = false)))),
            versionCode = 1,
        )
        assertThat(flags.isEnabled(Flags.EsriImagery)).isFalse()
        assertThat(flags.isEnabled(Flags.PlaysLike)).isFalse()
    }

    @Test
    fun aFlagThatIsOffBeatsThePlayersSwitchAndReachesTheWatch() {
        val off = AppSettings(aerialImagery = true, playsLike = true, imageryAllowed = false, playsLikeAllowed = false)
        assertThat(off.useImagery).isFalse()
        assertThat(off.usePlaysLike).isFalse()
        assertThat(off.forWatch.aerialImagery).isFalse()
        assertThat(off.forWatch.playsLike).isFalse()
        // The player's own choice is kept, so it applies again when the flag comes back.
        assertThat(off.aerialImagery).isTrue()
        assertThat(off.playsLike).isTrue()
    }

    @Test
    fun aFlagThatIsOnLeavesThePlayersSwitchInCharge() {
        val on = AppSettings(aerialImagery = false, playsLike = false)
        assertThat(on.useImagery).isFalse()
        assertThat(on.usePlaysLike).isFalse()
        assertThat(AppSettings().useImagery).isTrue()
        assertThat(AppSettings().usePlaysLike).isTrue()
    }
}
