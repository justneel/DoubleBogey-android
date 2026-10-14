package com.justneel.golfrangefinder.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.home.HomeStats
import com.justneel.golfrangefinder.phone.home.HomeUI
import com.justneel.golfrangefinder.phone.home.HomeViewState
import com.justneel.golfrangefinder.phone.home.LiveRound
import com.justneel.golfrangefinder.phone.home.RecentRound
import com.justneel.golfrangefinder.phone.ui.BottomTab
import com.justneel.golfrangefinder.phone.ui.GolfBottomBar

private val round = Fixtures.round

private val recent = listOf(
    RecentRound(round.id, "Franklin Canyon", round.startedAtMs, holes = round.holes.size, strokes = round.totalStrokes, putts = round.totalPutts, scoreToPar = round.scoreToPar),
)

private val stats = HomeStats(averageStrokes = round.totalStrokes.toDouble(), bestStrokes = round.totalStrokes, bestToPar = round.scoreToPar, roundsThisYear = 1)

/** The round in progress after three holes of the real round, with the fourth next. */
private val live = round.holes.take(3).let { played ->
    LiveRound(
        "Franklin Canyon", holeRef = 4, par = Fixtures.par(4), holesDone = 3, strokes = played.sumOf { it.strokes },
        putts = played.sumOf { it.putts }, scoreToPar = played.sumOf { it.strokes - it.par!! },
    )
}

/** The screen above the bottom bar, as the app lays it out. */
@Composable
private fun WithBottomBar(tab: BottomTab, roundInProgress: Boolean = false, content: @Composable () -> Unit) = PhonePreview {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        GolfBottomBar(selected = tab, onTab = {}, onPlay = {}, roundInProgress = roundInProgress)
    }
}

private fun home() = HomeUI(unused(), onResumeRound = {}, onRoundFinished = {}, onOpenRound = {}, onSeeAllRounds = {})

@PreviewTest
@Preview(name = "Home, no round in progress", device = PHONE)
@Composable
fun HomeWithRounds() = WithBottomBar(BottomTab.Home) {
    home().Content(HomeViewState(loading = false, watchConnected = true, stats = stats, recentRounds = recent))
}

@PreviewTest
@Preview(name = "Home, round in progress", device = PHONE)
@Composable
fun HomeRoundInProgress() = WithBottomBar(BottomTab.Home, roundInProgress = true) {
    home().Content(
        HomeViewState(
            loading = false, watchConnected = true, stats = stats, recentRounds = recent,
            liveRound = live,
        ),
    )
}

@PreviewTest
@Preview(name = "Home, first launch", device = PHONE)
@Composable
fun HomeFirstLaunch() = WithBottomBar(BottomTab.Home) { home().Content(HomeViewState(loading = false)) }

@PreviewTest
@Preview(name = "Home, watch off", device = PHONE)
@Composable
fun HomeWatchOff() = WithBottomBar(BottomTab.Home) {
    home().Content(HomeViewState(loading = false, watchEnabled = false, stats = stats, recentRounds = recent))
}
