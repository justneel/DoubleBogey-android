package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.shared.geo.LatLng
import com.justneel.golfrangefinder.shared.round.HoleScore
import com.justneel.golfrangefinder.shared.round.Round
import com.justneel.golfrangefinder.shared.round.Shot
import com.justneel.golfrangefinder.shared.round.ShotRating
import com.justneel.golfrangefinder.wear.data.course.CourseSummary
import com.justneel.golfrangefinder.wear.start.StartUI
import com.justneel.golfrangefinder.wear.start.StartViewState
import com.justneel.golfrangefinder.wear.start.WaitingUI
import com.justneel.golfrangefinder.wear.summary.SummaryUI
import com.justneel.golfrangefinder.wear.summary.SummaryViewState

private val buchanan = CourseSummary(Fixtures.course.osmId, Fixtures.course.name ?: "", Fixtures.course.holes.size)

@PreviewTest
@Preview(name = "Waiting for the phone", device = ROUND_WATCH)
@Composable
fun WaitingForThePhone() {
    WatchPreview { WaitingUI().Content() }
}

@PreviewTest
@Preview(name = "Debug start", device = ROUND_WATCH)
@Composable
fun StartScreen() {
    WatchPreview {
        StartUI(unused(), onStart = { _, _ -> }, onResume = {})
            .Content(StartViewState(loading = false, course = buchanan, startingHole = 1), onStartClick = {})
    }
}

@PreviewTest
@Preview(name = "Debug start with a round to resume", device = ROUND_WATCH)
@Composable
fun StartScreenWithResume() {
    WatchPreview {
        StartUI(unused(), onStart = { _, _ -> }, onResume = {})
            .Content(StartViewState(loading = false, course = buchanan, startingHole = 4, canResume = true), onStartClick = {})
    }
}

private fun shot(hole: Int, stroke: Int) =
    Shot(holeRef = hole, strokeNumber = stroke, clubId = "driver", rating = ShotRating.Good, from = LatLng(0.0, 0.0), timestampMs = 0L)

@PreviewTest
@Preview(name = "Round summary", device = ROUND_WATCH)
@Composable
fun RoundSummary() {
    val round = Round(
        id = "r1", courseId = Fixtures.course.osmId, courseName = Fixtures.course.name, startedAtMs = 0L,
        holes = listOf(
            HoleScore(1, listOf(shot(1, 1), shot(1, 2)), putts = 2),
            HoleScore(2, listOf(shot(2, 1), shot(2, 2), shot(2, 3)), putts = 3),
            HoleScore(3, listOf(shot(3, 1), shot(3, 2)), putts = 1),
        ),
    )
    WatchPreview { SummaryUI(unused(), onDone = {}).Content(SummaryViewState(loading = false, round = round)) }
}
