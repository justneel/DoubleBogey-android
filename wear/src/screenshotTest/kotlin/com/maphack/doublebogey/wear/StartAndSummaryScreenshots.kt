package com.maphack.doublebogey.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.maphack.doublebogey.wear.data.course.CourseSummary
import com.maphack.doublebogey.wear.start.LoadingUI
import com.maphack.doublebogey.wear.start.StartUI
import com.maphack.doublebogey.wear.start.StartViewState
import com.maphack.doublebogey.wear.start.WaitingUI
import com.maphack.doublebogey.wear.summary.SummaryUI
import com.maphack.doublebogey.wear.update.UpdateRequiredUI
import com.maphack.doublebogey.wear.update.UpdateRequiredViewState
import com.maphack.doublebogey.wear.summary.SummaryViewState

private val franklinCanyon = CourseSummary(Fixtures.course.osmId, Fixtures.course.name ?: "", Fixtures.course.holes.size)

@PreviewTest
@Preview(name = "Waiting for the phone", device = ROUND_WATCH)
@Composable
fun WaitingForThePhone() {
    WatchPreview { WaitingUI().Content() }
}

@PreviewTest
@Preview(name = "Loading", device = ROUND_WATCH)
@Composable
fun LoadingScreen() {
    WatchPreview { LoadingUI().Content() }
}

@PreviewTest
@Preview(name = "Update required", device = ROUND_WATCH)
@Composable
fun UpdateRequired() {
    WatchPreview { UpdateRequiredUI().Content(UpdateRequiredViewState()) }
}

@PreviewTest
@Preview(name = "Debug start", device = ROUND_WATCH)
@Composable
fun StartScreen() {
    WatchPreview {
        StartUI(unused(), onStart = { _, _ -> }, onResume = {})
            .Content(StartViewState(loading = false, course = franklinCanyon, startingHole = 1), onStartClick = {})
    }
}

@PreviewTest
@Preview(name = "Debug start with a round to resume", device = ROUND_WATCH)
@Composable
fun StartScreenWithResume() {
    WatchPreview {
        StartUI(unused(), onStart = { _, _ -> }, onResume = {})
            .Content(StartViewState(loading = false, course = franklinCanyon, startingHole = 4, canResume = true), onStartClick = {})
    }
}

@PreviewTest
@Preview(name = "Round summary", device = ROUND_WATCH)
@Composable
fun RoundSummary() {
    WatchPreview { SummaryUI(unused(), onDone = {}).Content(SummaryViewState(loading = false, round = Fixtures.round)) }
}

@PreviewTest
@Preview(name = "Round summary with activity", device = ROUND_WATCH)
@Composable
fun RoundSummaryWithActivity() {
    WatchPreview { SummaryUI(unused(), onDone = {}).Content(SummaryViewState(loading = false, round = Fixtures.round, exercise = Fixtures.exercise)) }
}
