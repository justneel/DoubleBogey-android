package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.wear.round.RowStatus
import com.justneel.golfrangefinder.wear.round.ScoreCountersUI
import com.justneel.golfrangefinder.wear.round.ScorecardRow
import com.justneel.golfrangefinder.wear.round.ScorecardUI

/** Hole 5 is being played. Hole 3 was skipped, and the others before it are scored. */
private val rows = listOf(
    ScorecardRow(1, par = 4, shots = 3, putts = 2, status = RowStatus.Played),
    ScorecardRow(2, par = 3, shots = 2, putts = 2, status = RowStatus.Played),
    ScorecardRow(3, par = 3, shots = null, putts = null, status = RowStatus.Skipped),
    ScorecardRow(4, par = 4, shots = 4, putts = 3, status = RowStatus.Played),
    ScorecardRow(5, par = 3, shots = null, putts = null, status = RowStatus.Current),
    ScorecardRow(6, par = 4, shots = null, putts = null, status = RowStatus.Upcoming),
)

@PreviewTest
@Preview(name = "Scorecard", device = ROUND_WATCH)
@Composable
fun ScorecardDuringARound() {
    WatchPreview { ScorecardUI(rows, onEdit = {}, onClose = {}) }
}

@PreviewTest
@Preview(name = "Fix an earlier hole's score", device = ROUND_WATCH)
@Composable
fun FixAnEarlierScore() {
    WatchPreview {
        ScoreCountersUI(key = 4, title = "Hole 4 · Par 4", initialShots = 4, initialPutts = 3, onSave = { _, _ -> })
    }
}

@PreviewTest
@Preview(name = "Enter the score of a skipped hole", device = ROUND_WATCH)
@Composable
fun EnterASkippedScore() {
    WatchPreview {
        ScoreCountersUI(key = 3, title = "Hole 3 · Par 3", initialShots = 0, initialPutts = 2, onSave = { _, _ -> })
    }
}
