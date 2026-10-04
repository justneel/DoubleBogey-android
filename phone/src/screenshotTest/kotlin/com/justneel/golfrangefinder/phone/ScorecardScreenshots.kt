package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.scorecard.HoleStatus
import com.justneel.golfrangefinder.phone.scorecard.ScorecardRow
import com.justneel.golfrangefinder.phone.scorecard.ScorecardUI
import com.justneel.golfrangefinder.phone.scorecard.ScorecardViewState
import com.justneel.golfrangefinder.phone.summary.ClubUse
import com.justneel.golfrangefinder.phone.summary.LongestShot
import com.justneel.golfrangefinder.phone.summary.RoundSummaryUI
import com.justneel.golfrangefinder.phone.summary.RoundSummaryViewState
import com.justneel.golfrangefinder.phone.summary.SummaryHole

private val yards = listOf(281, 146, 155, 329, 124, 130, 271, 198, 258)
private val pars = listOf(4, 3, 3, 4, 3, 3, 4, 3, 4)

/** Nine holes of Buchanan Fields, with the first [played] saved with these strokes and putts, and the next one in progress. */
private fun scorecard(strokes: List<Int>, putts: List<Int>): ScorecardViewState {
    val rows = pars.indices.map { i ->
        val status = when {
            i < strokes.size -> HoleStatus.Played
            i == strokes.size -> HoleStatus.Current
            else -> HoleStatus.Upcoming
        }
        ScorecardRow(i + 1, yards[i], pars[i], putts.getOrNull(i), strokes.getOrNull(i), status)
    }
    return ScorecardViewState(
        loading = false, hasRound = true, courseName = "Buchanan Fields Golf Course", rows = rows,
        strokes = strokes.sum(), putts = putts.sum(), scoreToPar = strokes.indices.sumOf { strokes[it] - pars[it] }, holesPlayed = strokes.size,
    )
}

@PreviewTest
@Preview(name = "Scorecard, three holes in", device = PHONE)
@Composable
fun ScorecardThreeHolesIn() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(strokes = listOf(4, 4, 5), putts = listOf(2, 2, 2)))
}

@PreviewTest
@Preview(name = "Scorecard, just started", device = PHONE)
@Composable
fun ScorecardJustStarted() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(strokes = emptyList(), putts = emptyList()))
}

@PreviewTest
@Preview(name = "Scorecard, a good run", device = PHONE)
@Composable
fun ScorecardAGoodRun() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(strokes = listOf(2, 3, 1, 4, 6, 2), putts = listOf(1, 1, 0, 2, 3, 1)))
}

private val clubs = listOf(ClubUse("Driver", shots = 6, averageYards = 241), ClubUse("7 Iron", shots = 4, averageYards = 152), ClubUse("PW", shots = 3, averageYards = 112))

private fun summary(strokes: List<Int>, holePars: List<Int?>) = RoundSummaryViewState(
    loading = false, courseName = "Buchanan Fields Golf Course", startedAtMs = 1_759_410_000_000L, durationMinutes = 132,
    strokes = strokes.sum(),
    scoreToPar = if (holePars.all { it != null }) strokes.indices.sumOf { strokes[it] - holePars[it]!! } else null,
    holes = strokes.indices.map { SummaryHole(it + 1, holePars[it], strokes[it]) },
    putts = 17, longest = LongestShot(262, "Driver", holeRef = 1), clubs = clubs,
)

@PreviewTest
@Preview(name = "Summary, nine holes", device = PHONE)
@Composable
fun SummaryNineHoles() = PhonePreview {
    RoundSummaryUI(unused(), onDone = {}).Content(summary(listOf(4, 4, 5, 4, 2, 4, 6, 4, 5), pars))
}

@PreviewTest
@Preview(name = "Summary, eighteen holes under par", device = PHONE)
@Composable
fun SummaryEighteenHoles() = PhonePreview {
    val strokes = listOf(4, 3, 3, 4, 3, 2, 4, 3, 4, 5, 3, 3, 3, 2, 4, 3, 5, 4)
    RoundSummaryUI(unused(), onDone = {}).Content(summary(strokes, (pars + pars)))
}

@PreviewTest
@Preview(name = "Summary, pars not saved", device = PHONE)
@Composable
fun SummaryWithoutPars() = PhonePreview {
    RoundSummaryUI(unused(), onDone = {}).Content(summary(listOf(4, 4, 5), listOf(null, null, null)).copy(clubs = clubs.take(2)))
}
