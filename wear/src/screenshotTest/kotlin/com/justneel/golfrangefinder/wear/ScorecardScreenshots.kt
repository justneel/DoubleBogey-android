package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.wear.round.RowStatus
import com.justneel.golfrangefinder.wear.round.ScoreCountersUI
import com.justneel.golfrangefinder.wear.round.ScorecardRow
import com.justneel.golfrangefinder.wear.round.HolesPageUI

private fun played(ref: Int) = Fixtures.score(ref).let { ScorecardRow(ref, par = Fixtures.hole(ref).par, shots = it.strokes - it.putts, putts = it.putts, status = RowStatus.Played) }

/** Hole 5 is being played. Hole 3 was skipped, and the others before it are scored. */
private val rows = listOf(
    played(1),
    played(2),
    ScorecardRow(3, par = Fixtures.hole(3).par, shots = null, putts = null, status = RowStatus.Skipped),
    played(4),
    ScorecardRow(5, par = Fixtures.hole(5).par, shots = null, putts = null, status = RowStatus.Current),
    ScorecardRow(6, par = Fixtures.hole(6).par, shots = null, putts = null, status = RowStatus.Upcoming),
)

@PreviewTest
@Preview(name = "Holes page", device = ROUND_WATCH)
@Composable
fun HolesPage() {
    WatchPreview { HolesPageUI(rows, onSelect = {}) }
}

@PreviewTest
@Preview(name = "Fix an earlier hole's score", device = ROUND_WATCH)
@Composable
fun FixAnEarlierScore() {
    WatchPreview {
        ScoreCountersUI(key = 4, title = "Hole 4 · Par 3", initialShots = 1, initialPutts = 2, onSave = { _, _, _ -> })
    }
}

@PreviewTest
@Preview(name = "Enter the score of a skipped hole", device = ROUND_WATCH)
@Composable
fun EnterASkippedScore() {
    WatchPreview {
        ScoreCountersUI(key = 3, title = "Hole 3 · Par 4", initialShots = 0, initialPutts = 2, onSave = { _, _, _ -> })
    }
}
