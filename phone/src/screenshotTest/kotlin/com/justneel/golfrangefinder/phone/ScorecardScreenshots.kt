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
import com.justneel.golfrangefinder.shared.round.Round
import kotlin.math.roundToInt

private const val TEE = "white"
private val holeRefs = (1..18).toList()
private val yards = holeRefs.map { Fixtures.course.scorecard!!.yards(TEE, it) ?: Fixtures.hole(it).lengthYards.toInt() }
private val pars = holeRefs.map { Fixtures.par(it) }
private val realStrokes = Fixtures.round.holes.map { it.strokes }
private val realPutts = Fixtures.round.holes.map { it.putts }

/** The holes of Franklin Canyon, with the first holes saved with these strokes and putts, and the next one in progress. */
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
        loading = false, hasRound = true, courseName = "Franklin Canyon Golf Course", rows = rows,
        strokes = strokes.sum(), putts = putts.sum(), scoreToPar = strokes.indices.sumOf { strokes[it] - pars[it] }, holesPlayed = strokes.size,
    )
}

@PreviewTest
@Preview(name = "Scorecard, three holes in", device = PHONE)
@Composable
fun ScorecardThreeHolesIn() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(realStrokes.take(3), realPutts.take(3)))
}

@PreviewTest
@Preview(name = "Scorecard, just started", device = PHONE)
@Composable
fun ScorecardJustStarted() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(strokes = emptyList(), putts = emptyList()))
}

@PreviewTest
@Preview(name = "Scorecard, nine holes in", device = PHONE)
@Composable
fun ScorecardNineHolesIn() = PhonePreview {
    ScorecardUI(unused(), onBack = {}, onFinished = {}).Content(scorecard(realStrokes.take(9), realPutts.take(9)))
}

private fun summary(round: Round, holeCount: Int = round.holes.size, clubCount: Int = 3): RoundSummaryViewState {
    val holes = round.holes.take(holeCount)
    val shots = holes.flatMap { it.shots }
    fun clubName(id: String) = Fixtures.club(id)?.name ?: id
    val longest = shots.filter { it.measuredDistanceYards != null }.maxByOrNull { it.measuredDistanceYards!! }
    val par = holes.map { it.par }
    return RoundSummaryViewState(
        loading = false, courseName = round.courseName, startedAtMs = round.startedAtMs,
        durationMinutes = round.finishedAtMs?.let { ((it - round.startedAtMs) / 60_000L).toInt() },
        strokes = holes.sumOf { it.strokes },
        scoreToPar = if (par.all { it != null }) holes.sumOf { it.strokes } - par.sumOf { it!! } else null,
        holes = holes.map { SummaryHole(it.holeRef, it.par, it.strokes) },
        putts = holes.sumOf { it.putts },
        longest = longest?.let { LongestShot(it.measuredDistanceYards!!, clubName(it.clubId), it.holeRef) },
        clubs = shots.groupBy { it.clubId }
            .map { (id, used) -> ClubUse(clubName(id), used.size, used.mapNotNull { it.measuredDistanceYards }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()) }
            .sortedByDescending { it.shots }.take(clubCount),
    )
}

@PreviewTest
@Preview(name = "Summary, nine holes", device = PHONE)
@Composable
fun SummaryNineHoles() = PhonePreview {
    RoundSummaryUI(unused(), onDone = {}).Content(summary(Fixtures.round, holeCount = 9))
}

@PreviewTest
@Preview(name = "Summary, eighteen holes", device = PHONE)
@Composable
fun SummaryEighteenHoles() = PhonePreview {
    RoundSummaryUI(unused(), onDone = {}).Content(summary(Fixtures.round))
}

@PreviewTest
@Preview(name = "Summary, eighteen holes with activity", device = PHONE)
@Composable
fun SummaryEighteenHolesWithActivity() = PhonePreview {
    RoundSummaryUI(unused(), onDone = {}).Content(summary(Fixtures.round).copy(exercise = Fixtures.exercise))
}

@PreviewTest
@Preview(name = "Summary, pars not saved", device = PHONE)
@Composable
fun SummaryWithoutPars() = PhonePreview {
    val round = Fixtures.round.copy(holes = Fixtures.round.holes.take(3).map { it.copy(par = null) })
    RoundSummaryUI(unused(), onDone = {}).Content(summary(round, clubCount = 2))
}
