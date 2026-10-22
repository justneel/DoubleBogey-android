package com.maphack.doublebogey.wear.round

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The line the debug log gets for what the map page shows, so a log can say why a button was or wasn't there. */
class RoundViewStateTest {
    @Test
    fun theSummaryNamesTheBottomButtonAndWhatDecidesIt() {
        val state = RoundViewState(loading = false, holeRef = 5, shots = 2, yardsToPin = 40, hasGpsFix = true)

        assertThat(state.screenSummary).contains("hole 5")
        assertThat(state.screenSummary).contains("shot 3")
        assertThat(state.screenSummary).contains("pin 40 yd")
        assertThat(state.screenSummary).contains("bottom button: none (onGreen=false canMarkBall=false closeToGreen=false)")

        assertThat(state.copy(onGreen = true).screenSummary).contains("bottom button: Save hole (onGreen=true")
        // Coming up to the green with a shot still being tracked, the button finishes that shot instead.
        assertThat(state.copy(canMarkBall = true, closeToGreen = true).screenSummary).contains("bottom button: Finish tracking")
    }

    @Test
    fun theSummaryChangesWhenWhatIsShownChanges() {
        val state = RoundViewState(loading = false)

        assertThat(state.copy(onGreen = true).screenSummary).isNotEqualTo(state.screenSummary)
        assertThat(state.copy(yardsToPin = 120).screenSummary).isNotEqualTo(state.screenSummary)
        // A fix that changes nothing on screen doesn't make a new line.
        assertThat(state.copy().screenSummary).isEqualTo(state.screenSummary)
    }
}
